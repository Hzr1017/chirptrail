package com.chirptrail.dto;

/** 活动新增 / 编辑请求参数 */
public class ActivityForm {
    public String title;
    public String cover;
    public String description;
    public Long regionId;
    public String startTime;
    public String endTime;
    public String signupDeadline;
    public Integer quota;
    public Integer points;
    public String organizer;
    public String status;
}
