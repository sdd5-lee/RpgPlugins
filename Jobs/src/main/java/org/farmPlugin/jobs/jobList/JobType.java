package org.farmPlugin.jobs.jobList;

public enum JobType {
    MINER("광부", "광석 채굴 시 랜덤 광물 직업아이템 및 랜덤상자 획득"),
    FARMER("농부", "작물 수확 시 확률로 등급별(은/금/다이아) 작물 획득"),
    FISHERMAN("낚시꾼", "낚시 성공 시 확률로 추가적인 등급별(은/금/다이아) 생선 획득"),
    ADVENTURER("모험가", "몬스터 처치 시 직업 아이템 및 랜덤상자 획득"),
    ARCHITECT("건축가", "벌목(나무 캐기) 시 직업 아이템 및 랜덤상자 획득");

    private final String name;
    private final String description;

    JobType(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
}