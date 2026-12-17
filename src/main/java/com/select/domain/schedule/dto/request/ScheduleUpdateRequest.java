package com.select.domain.schedule.dto.request;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

public class ScheduleUpdateRequest {
    @Size(max = 100)
    @Pattern(regexp = ScheduleCreateRequest.VISIBLE_TITLE, message = "일정 제목을 입력해 주세요.")
    private String title;
    @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}")
    private String scheduledDate;
    @Pattern(regexp = "\\d{2}:\\d{2}")
    private String scheduledTime;
    @Size(max = 500)
    private String memo;
    private boolean memoProvided;

    public String getTitle() { return title; }
    public String getScheduledDate() { return scheduledDate; }
    public String getScheduledTime() { return scheduledTime; }
    public String getMemo() { return memo; }
    public boolean hasMemo() { return memoProvided; }

    @JsonSetter(nulls = Nulls.FAIL)
    @JsonDeserialize(using = ScheduleStringDeserializer.class)
    public void setTitle(String title) { this.title = title.strip(); }

    @JsonSetter(nulls = Nulls.FAIL)
    @JsonDeserialize(using = ScheduleStringDeserializer.class)
    public void setScheduledDate(String scheduledDate) { this.scheduledDate = scheduledDate; }

    @JsonSetter(nulls = Nulls.FAIL)
    @JsonDeserialize(using = ScheduleStringDeserializer.class)
    public void setScheduledTime(String scheduledTime) { this.scheduledTime = scheduledTime; }

    @JsonSetter(nulls = Nulls.SET)
    @JsonDeserialize(using = ScheduleStringDeserializer.class)
    public void setMemo(String memo) {
        // 생략은 기존 값 유지, 명시적 null은 삭제다.
        this.memoProvided = true;
        this.memo = memo;
    }
}
