package org.rpg.rpgCore.settings;

import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.Collection;
import java.util.List;

/** RpgCore가 읽는 목록의 종류. */
public enum EntryKind {
    CONDITION("조건") {
        @Override
        Collection<EntryType> types(RpgCoreApi core) {
            return core.conditionTypes();
        }

        @Override
        void check(RpgCoreApi core, List<?> entries) {
            core.parseConditions(entries);
        }
    },
    REWARD("보상") {
        @Override
        Collection<EntryType> types(RpgCoreApi core) {
            return core.rewardTypes();
        }

        @Override
        void check(RpgCoreApi core, List<?> entries) {
            core.parseRewards(entries);
        }
    };

    final String noun;

    EntryKind(String noun) {
        this.noun = noun;
    }

    abstract Collection<EntryType> types(RpgCoreApi core);

    /** @throws IllegalArgumentException 하나라도 잘못되면 */
    abstract void check(RpgCoreApi core, List<?> entries);

    /** 등록되지 않은 종류면 직접 적는 칸만 있는 것을 준다. */
    EntryType type(RpgCoreApi core, String id) {
        for (EntryType type : types(core)) if (type.id().equals(id)) return type;
        return EntryType.raw(id);
    }
}
