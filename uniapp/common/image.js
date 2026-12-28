// 图片工具：选择后的临时文件 / blob 地址 → dataURL → 压缩为 JPEG dataURL（离线模式上传、端侧识别共用）
export function pathToDataUrl(path) {
  return new Promise((resolve, reject) => {
    // #ifdef H5
    fetch(path).then((r) => r.blob()).then((blob) => {
      const fr = new FileReader()
      fr.onload = () => resolve(fr.result)
      fr.onerror = () => reject(fr.error || new Error('读取图片失败'))
      fr.readAsDataURL(blob)
    }).catch((e) => reject(e))
    // #endif
    // #ifndef H5
    if (typeof plus !== 'undefined' && plus.io) {
      plus.io.resolveLocalFileSystemURL(path, (entry) => {
        entry.file((file) => {
          const fr = new plus.io.FileReader()
          fr.onload = (e) => resolve(e.target.result)
          fr.onerror = () => reject(new Error('读取图片失败'))
          fr.readAsDataURL(file)
        }, () => reject(new Error('读取图片失败')))
      }, () => reject(new Error('读取图片失败')))
    } else {
      reject(new Error('当前环境不支持读取本地图片'))
    }
    // #endif
  })
}

export function compressDataUrl(dataUrl, maxDim = 1080, quality = 0.82) {
  return new Promise((resolve) => {
    try {
      const img = new Image()
      img.onload = () => {
        let w = img.naturalWidth || img.width
        let h = img.naturalHeight || img.height
        if (Math.max(w, h) > maxDim) { const k = maxDim / Math.max(w, h); w = Math.round(w * k); h = Math.round(h * k) }
        const cv = document.createElement('canvas')
        cv.width = w
        cv.height = h
        cv.getContext('2d').drawImage(img, 0, 0, w, h)
        resolve({ dataUrl: cv.toDataURL('image/jpeg', quality), width: w, height: h })
      }
      img.onerror = () => resolve({ dataUrl, width: 0, height: 0 })
      img.src = dataUrl
    } catch (e) {
      resolve({ dataUrl, width: 0, height: 0 })
    }
  })
}

export function dataUrlSizeKb(dataUrl) {
  return Math.round(String(dataUrl || '').length * 0.75 / 1024)
}
