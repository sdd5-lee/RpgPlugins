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
}
