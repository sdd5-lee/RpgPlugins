package org.rpg.rpgDungeon.run;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

/** 던전에 들어와 있는 유저 한 명. */
public final class Member {

    public enum State {
        ALIVE,
        /** 쓰러져서 동료를 기다린다. */
        DOWNED,
        /** 이번 도전에서는 관전만 한다. */
        OUT
    }

    private final UUID id;
    private final String name;
    State state = State.ALIVE;
    /** 접속이 끊긴 뒤 지난 시간(틱). 접속 중이면 0. */
    int awayTime;
    boolean fighting;
    double dealt;
    double healed;
    double taken;
    private boolean held;
    private boolean carrying;

    Member(Player player) {
        id = player.getUniqueId();
        name = player.getName();
    }

    void reset(boolean joins) {
        state = State.ALIVE;
        fighting = joins;
        dealt = 0;
        healed = 0;
        taken = 0;
        held = false;
        carrying = false;
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public State state() {
        return state;
    }

    /** 이번 도전에 처음부터 함께했는지. */
    public boolean fighting() {
        return fighting;
    }

    public double dealt() {
        return dealt;
    }

    public double healed() {
        return healed;
    }

    public double taken() {
        return taken;
    }

    public void addDealt(double amount) {
        dealt += amount;
    }

    public void addHealed(double amount) {
        healed += amount;
    }

    public void addTaken(double amount) {
        taken += amount;
    }

    /** 접속하지 않았으면 null. */
    public Player player() {
        return Bukkit.getPlayer(id);
    }

    /** 싸울 수 있는 상태로 서 있는지. */
    public boolean standing() {
        return state == State.ALIVE && player() != null;
    }

    /** 기믹에 붙잡혔는지. */
    public void setHeld(boolean held) {
        this.held = held;
    }

    public boolean held() {
        return held;
    }

    /** 기믹의 물건을 들고 있는지. */
    public void setCarrying(boolean carrying) {
        this.carrying = carrying;
    }

    public boolean carrying() {
        return carrying;
    }

    public boolean canMove() {
        return state != State.DOWNED && !held;
    }

    public boolean canAct() {
        return state == State.ALIVE && !held && !carrying;
    }
}
