# -*- coding: utf-8 -*-
"""
把 Android 原生构建（CMake 为 arm64-v8a 生成的 build.ninja / rules.ninja）改写成宿主机（Windows x64）构建脚本：
  - 编译器从 NDK clang 换成 Zig 包装器（zig-cc.bat / zig-cxx.bat / zig-ar.bat / zig-ranlib.bat）
  - 去掉 Android 专有编译开关（--target/--sysroot/-DANDROID/-fPIC/...）
  - 追加 host_llama_test.exe 的编译链接规则（ct_engine.cpp + host_test.cpp + 四个静态库）
用途：在没有安卓真机/模拟器时，用真实 Qwen3.5-4B GGUF 验证与 APK 内完全相同的推理核心 ct_engine.cpp。
用法：python make_host_ninja.py <android_cxx_dir> <out_dir>
"""
import os
import re
import shutil
import sys

SRC_CPP = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
ZIG_BIN = r'E:\tools\zig\bin'

DROP_FLAGS = {
    '-g', '-DANDROID', '-fdata-sections', '-ffunction-sections', '-funwind-tables',
    '-fstack-protector-strong', '-no-canonical-prefixes', '-D_FORTIFY_SOURCE=2', '-Wformat',
    '-Werror=format-security', '-fPIC', '-Xclang', '-fno-pch-timestamp', '-static-libstdc++',
    '-Qunused-arguments', '-Werror=format', '-Wformat=2', '-fvisibility=hidden',
}


def clean_flags(line):
    prefix, rest = line.split('=', 1)
    toks = rest.strip().split()
    out = []
    for t in toks:
        if t in DROP_FLAGS:
            continue
        if t.startswith('-Wl,') or t.startswith('-Werror='):
            continue
        if t in ('-MD', '-MT', '-MF'):
            out.append(t)
            continue
        out.append(t)
    return prefix + '= ' + ' '.join(out) + '\n'


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(1)
    cxx_dir = os.path.abspath(sys.argv[1])
    out_dir = os.path.abspath(sys.argv[2])
    os.makedirs(os.path.join(out_dir, 'CMakeFiles'), exist_ok=True)
    os.makedirs(os.path.join(out_dir, 'host'), exist_ok=True)

    # ---------- rules.ninja
    rules = open(os.path.join(cxx_dir, 'CMakeFiles', 'rules.ninja'), encoding='utf-8').read()
    ndk_clang = re.compile(r'E:\\android-sdk\\ndk\\[^ ]*?\\bin\\clang\+\+\.exe( --target=\S+)?( --sysroot=\S+)?')
    ndk_clangc = re.compile(r'E:\\android-sdk\\ndk\\[^ ]*?\\bin\\clang\.exe( --target=\S+)?( --sysroot=\S+)?')
    rules = ndk_clang.sub(lambda m: ZIG_BIN + r'\zig-cxx.bat', rules)
    rules = ndk_clangc.sub(lambda m: ZIG_BIN + r'\zig-cc.bat', rules)
    rules = rules.replace(r'E:\android-sdk\ndk\android-ndk-r27c\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-ar.exe',
                          r'%s\zig-ar.bat' % ZIG_BIN)
    rules = rules.replace(r'E:\android-sdk\ndk\android-ndk-r27c\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-ranlib.exe',
                          r'%s\zig-ranlib.bat' % ZIG_BIN)
    rules = re.sub(r'rule RERUN_CMAKE\n(?:  [^\n]*\n)+', '', rules)
    open(os.path.join(out_dir, 'CMakeFiles', 'rules.ninja'), 'w', encoding='utf-8', newline='\n').write(rules)

    # ---------- build.ninja
    lines = open(os.path.join(cxx_dir, 'build.ninja'), encoding='utf-8').read().splitlines(True)
    out = []
    skip_target = False
    arm_vars = {}           # 记录 arch/arm 目标原有的 DEFINES/INCLUDES，供 x86 目标复用
    cur_build = None
    in_ggml_cpu = False
    x86_flags = ['-DGGML_AVX', '-DGGML_AVX2', '-DGGML_FMA', '-DGGML_F16C']
    x86_cflags = ['-mavx', '-mavx2', '-mfma', '-mf16c']
    for ln in lines:
        if ln.startswith('build '):
            cur_build = ln
            in_ggml_cpu = 'CMakeFiles/ggml-cpu.dir/' in ln
        if cur_build and '/arch/arm/' in cur_build and ln.startswith('  DEFINES = '):
            arm_vars.setdefault(cur_build.split(':')[0].split('/')[-1], {})['DEFINES'] = ln.split('=', 1)[1].strip()
        if cur_build and '/arch/arm/' in cur_build and ln.startswith('  INCLUDES = '):
            arm_vars.setdefault(cur_build.split(':')[0].split('/')[-1], {})['INCLUDES'] = ln.split('=', 1)[1].strip()
        # 去掉共享库链接目标（chirptrail_native.so 只在 Android 上有意义）
        if ln.startswith('build ') and ('libchirptrail_native.so:' in ln or ln.startswith('build build.ninja:')
                                        or ln.startswith('build CMakeFiles/VerifyGlobs') or ln.startswith('build CMakeFiles/cmake.verify_globs')):
            skip_target = True
            continue
        if skip_target:
            if ln.startswith('build ') or ln.startswith('#'):
                skip_target = False
            else:
                continue
        if ln.startswith('  DEFINES = ') and in_ggml_cpu:
            ln = ln.rstrip('\n') + ' ' + ' '.join(x86_flags) + '\n'
        if ln.startswith('  FLAGS = '):
            ln = clean_flags(ln)
            if in_ggml_cpu:
                ln = ln.rstrip('\n') + ' ' + ' '.join(x86_cflags) + '\n'
        # 静态库成员里的 arch/arm 目标在 x86 宿主机上是空实现且会与通用实现（quants.c/repack.cpp）重名，直接剔除，
        # 并换成 x86 的 arch 目标（提供 AVX2 版本的 vec_dot / repack 实现）
        if ln.startswith('build ') and 'libggml-cpu.a:' in ln and '/arch/arm/' in ln:
            toks = [t for t in ln.split() if '/arch/arm/' not in t]
            marker = toks.index('||') if '||' in toks else len(toks)
            toks[marker:marker] = ['host/ggml_x86_quants.obj', 'host/ggml_x86_repack.obj', 'host/ggml_x86_cpu_feats.obj']
            ln = ' '.join(toks) + '\n'
        out.append(ln)

    x86_def_c   = arm_vars.get('quants.c.o', {}).get('DEFINES', '-DGGML_USE_CPU_REPACK')
    x86_inc_c   = arm_vars.get('quants.c.o', {}).get('INCLUDES', '')
    x86_def_cxx = arm_vars.get('repack.cpp.o', {}).get('DEFINES', '-DGGML_USE_CPU_REPACK')
    x86_inc_cxx = arm_vars.get('repack.cpp.o', {}).get('INCLUDES', '')
    x86_simd = '-mavx2 -mfma -mf16c -DGGML_AVX2 -DGGML_FMA -DGGML_F16C'
    gsrc = SRC_CPP.replace('\\', '/') + '/llama/ggml/src'

    host_rules = r'''
#############################################
# 宿主机验证程序（ct_engine + host_test + ggml x86 架构目标）
rule HOST_C_COMPILER
  depfile = $DEP_FILE
  deps = gcc
  command = %(zig)s\zig-cc.bat $DEFINES $INCLUDES $FLAGS -MD -MT $out -MF $DEP_FILE -o $out -c $in
  description = [host] compiling C $out

rule HOST_CXX_COMPILER
  depfile = $DEP_FILE
  deps = gcc
  command = %(zig)s\zig-cxx.bat $DEFINES $INCLUDES $FLAGS -MD -MT $out -MF $DEP_FILE -o $out -c $in
  description = [host] compiling C++ $out

rule HOST_LINKER
  command = %(zig)s\zig-cxx.bat $FLAGS $in -o $out $LIBS
  description = [host] linking $out

build host/ggml_x86_quants.obj: HOST_C_COMPILER %(gesc)s/ggml-cpu/arch/x86/quants.c
  DEP_FILE = host/ggml_x86_quants.obj.d
  DEFINES = %(def_c)s %(simd)s
  FLAGS = -O3 -DNDEBUG -std=gnu11
  INCLUDES = %(inc_c)s

build host/ggml_x86_repack.obj: HOST_CXX_COMPILER %(gesc)s/ggml-cpu/arch/x86/repack.cpp
  DEP_FILE = host/ggml_x86_repack.obj.d
  DEFINES = %(def_cxx)s %(simd)s
  FLAGS = -O3 -DNDEBUG -std=c++17
  INCLUDES = %(inc_cxx)s

build host/ggml_x86_cpu_feats.obj: HOST_CXX_COMPILER %(gesc)s/ggml-cpu/arch/x86/cpu-feats.cpp
  DEP_FILE = host/ggml_x86_cpu_feats.obj.d
  DEFINES = %(def_cxx)s %(simd)s
  FLAGS = -O3 -DNDEBUG -std=c++17
  INCLUDES = %(inc_cxx)s

build host/ct_engine.obj: HOST_CXX_COMPILER %(esc)s/ct_engine.cpp
  DEP_FILE = host/ct_engine.obj.d
  DEFINES = -DNDEBUG
  FLAGS = -O2 -std=c++17 -pthread
  INCLUDES = -I%(src)s -I%(src)s/llama/include -I%(src)s/llama/ggml/include

build host/host_test.obj: HOST_CXX_COMPILER %(esc)s/host/host_test.cpp
  DEP_FILE = host/host_test.obj.d
  DEFINES = -DNDEBUG
  FLAGS = -O2 -std=c++17 -pthread
  INCLUDES = -I%(src)s -I%(src)s/llama/include -I%(src)s/llama/ggml/include

build host_llama_test.exe: HOST_LINKER host/host_test.obj host/ct_engine.obj llama/src/libllama.a llama/ggml/src/libggml.a llama/ggml/src/libggml-cpu.a llama/ggml/src/libggml-base.a llama/vendor/hash/libvendor-hash.a llama/vendor/wuffs/libvendor-wuffs.a
  FLAGS = -O2 -pthread -static
  LIBS = -lws2_32 -lbcrypt -lole32 -luuid -luserenv -lpsapi -lntdll

default host_llama_test.exe
''' % {'zig': ZIG_BIN, 'src': SRC_CPP.replace('\\', '/'), 'esc': SRC_CPP.replace('\\', '/').replace(':', '$:'),
       'gsrc': gsrc, 'gesc': gsrc.replace(':', '$:'), 'def_c': x86_def_c, 'inc_c': x86_inc_c, 'def_cxx': x86_def_cxx, 'inc_cxx': x86_inc_cxx, 'simd': x86_simd}
    out.append(host_rules)
    open(os.path.join(out_dir, 'build.ninja'), 'w', encoding='utf-8', newline='\n').write(''.join(out))
    print('written', out_dir, '| x86 defines:', x86_def_cxx[:80])


if __name__ == '__main__':
    main()
