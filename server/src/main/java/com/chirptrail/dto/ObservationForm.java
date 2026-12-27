package com.chirptrail.dto;

import java.util.List;

/** 观测上报 / 修改的请求参数对象（由 Gson 从 JSON 请求体反序列化） */
public class ObservationForm {
    public String proposedName;
    public String category;
    public Long regionId;
    public Integer count;
    public String observedAt;
    public String habitat;
    public String weather;
    public String description;
    public Double lng;
    public Double lat;
    public List<Long> imageIds;
    public List<AiCandidate> aiCandidates;

    /** AI 候选（前端回传时只保留 speciesId / name / confidence / source） */
    public static class AiCandidate {
        public Long speciesId;
        public String name;
        public Double confidence;
        public String source;
    }
}
