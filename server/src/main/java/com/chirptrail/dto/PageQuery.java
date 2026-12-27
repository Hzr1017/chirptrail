package com.chirptrail.dto;

/** 通用分页查询参数 */
public class PageQuery {
    public int page = 1;
    public int size = 10;
    public String keyword;
    public String status;
    public String category;
    public Long regionId;
    public String risk;
    public String startDate;
    public String endDate;
    public Long userId;
}
