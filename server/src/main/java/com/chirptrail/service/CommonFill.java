package com.chirptrail.service;

import java.util.Map;

/** 详情数据补全工具：把关联 ID 补充为可读名称，方便前端直接展示 */
public final class CommonFill {
    private CommonFill() {}

    public static void fillSpeciesNames(Map<String, Object> o) {
        if (o == null) return;
        Object top = o.get("aiTop1SpeciesId");
        if (top instanceof Number n) {
            String name = ObservationService.speciesName(n.longValue());
            if (!name.isEmpty()) o.put("aiTop1Name", name);
        }
    }
}
