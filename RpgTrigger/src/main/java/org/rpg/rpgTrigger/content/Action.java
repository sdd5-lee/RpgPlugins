package org.rpg.rpgTrigger.content;

import org.bukkit.entity.Player;

import java.util.List;

/** 트리거가 하는 일 하나. */
public interface Action {

    /**
     * 트리거를 움직인 유저와 그때의 상황.
     *
     * @param args 명령어 뒤에 적은 값. 명령어가 아니면 비어 있다
     */
    record Context(Player player, Trigger trigger, List<String> args) {
    }

    /** 설정이 잘못돼서 하지 못했다. 이유만 로그에 남긴다. */
    final class Failure extends RuntimeException {
        Failure(String message) {
            super(message);
        }
    }

    /**
     * 지금 할 수 없는 이유. 할 수 있으면 null.
     * 시작하기 전에 모두 확인해서, 도중에 막혀 기다리는 시간만 쓰는 일이 없게 한다.
     */
    default String problem(Context context) {
        return null;
    }

    /** @throws Failure 없는 명령어처럼 설정이 잘못됐으면 */
    void run(Context context);

    /** 다음 일을 하기 전에 기다린다. */
    record Wait(long ticks) implements Action {
        @Override
        public void run(Context context) {
        }
    }
}
