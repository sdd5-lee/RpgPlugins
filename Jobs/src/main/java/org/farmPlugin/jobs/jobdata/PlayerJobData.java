package org.farmPlugin.jobs.jobdata;

import org.farmPlugin.jobs.jobList.JobTier;
import org.farmPlugin.jobs.jobList.JobType;

import java.util.UUID;

public class PlayerJobData {
    private final UUID uuid;
    private JobType currentJob;
    private JobTier currentTier;

    // 신규 전직용 생성자
    public PlayerJobData(UUID uuid, JobType job) {
        this.uuid = uuid;
        this.currentJob = job;
        this.currentTier = JobTier.NORMAL;
    }
    public PlayerJobData(UUID uuid, JobType job,JobTier currentTier) {
        this.uuid = uuid;
        this.currentJob = job;
        this.currentTier = currentTier;
    }


    public UUID getUuid() { return uuid; }
    public JobType getCurrentJob() { return currentJob; }
    public JobTier getCurrentTier() { return currentTier; }

    public void setCurrentTier(JobTier tier) { this.currentTier = tier; }
    // 티어상승
    public void updateJob(JobType jobType){
        this.currentJob = jobType;
        this.currentTier = JobTier.NORMAL;
    }
}