package org.rpg.rpgSkill.mythic;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import io.lumine.mythic.bukkit.events.MythicReloadedEvent;
import io.lumine.mythic.core.skills.placeholders.PlaceholderMeta;
import io.lumine.mythic.core.skills.placeholders.types.MetaPlaceholder;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.rpg.rpgSkill.cast.Params;
import org.rpg.rpgSkill.cast.SkillActions;
import org.rpg.rpgSkill.cast.SkillCast;
import org.rpg.rpgSkill.cast.SkillEngine;
import org.rpg.rpgSkill.skill.SkillDefinition;

import java.util.ArrayList;
import java.util.List;

/** MythicMobs 스킬을 유저가 시전하게 하고, 우리 부품을 MythicMobs에 등록한다. MythicMobs가 있을 때만 불러온다. */
public final class MythicEngine implements SkillEngine, Listener {

    /** 시전 정보를 담아 두는 MythicMobs 변수의 이름. */
    private static final String CAST_VARIABLE = "rpgskill-cast";

    private final SkillActions actions;
    private int registered;

    public MythicEngine(SkillActions actions) {
        this.actions = actions;
        registerPlaceholder();
    }

    @EventHandler
    public void onMechanicLoad(MythicMechanicLoadEvent event) {
        SkillActions.Action action = actions.find(event.getMechanicName());
        if (action == null) return;
        registered++;
        event.register(new ActionMechanic(action, event.getConfig()));
    }

    @EventHandler
    public void onReload(MythicReloadedEvent event) {
        registerPlaceholder();
    }

    /** 지금까지 MythicMobs 스킬 파일에서 읽은 부품의 수. 0이면 MythicMobs가 우리보다 먼저 파일을 읽은 것이다. */
    public int registered() {
        return registered;
    }

    /** 다른 MythicMobs 부품의 숫자에 {@code <rpgskill.이름>}으로 스킬 수치를 쓸 수 있게 한다. */
    private void registerPlaceholder() {
        MythicBukkit.inst().getPlaceholderManager().register("rpgskill", new ValuePlaceholder());
    }

    @Override
    public boolean exists(String name) {
        return MythicBukkit.inst().getSkillManager().getSkill(name).isPresent();
    }

    @Override
    public boolean run(SkillCast cast, String name) {
        if (!exists(name)) {
            actions.warnOnce(cast, "MythicMobs 스킬이 없습니다: " + name);
            return false;
        }
        List<Entity> targets = cast.target() == null ? List.of() : List.of(cast.target());
        return MythicBukkit.inst().getAPIHelper().castSkill(cast.caster(), name, cast.caster(), cast.caster().getLocation(),
                targets, List.of(), 1f, metadata -> metadata.getVariables().putObject(CAST_VARIABLE, cast));
    }

    private static SkillCast castOf(SkillMetadata metadata) {
        if (!metadata.getVariables().has(CAST_VARIABLE)) return null;
        return metadata.getVariables().get(CAST_VARIABLE).get() instanceof SkillCast cast ? cast : null;
    }

    private static final class ValuePlaceholder implements MetaPlaceholder {

        @Override
        public String apply(PlaceholderMeta metadata, String name) {
            SkillCast cast = metadata instanceof SkillMetadata skill ? castOf(skill) : null;
            if (cast == null || name == null) return "0";
            try {
                return SkillDefinition.format(cast.value(name));
            } catch (IllegalArgumentException e) {
                return "0";
            }
        }
    }

    private final class ActionMechanic implements INoTargetSkill {

        private final SkillActions.Action action;
        private final MythicLineConfig config;

        private ActionMechanic(SkillActions.Action action, MythicLineConfig config) {
            this.action = action;
            this.config = config;
        }

        /** MythicMobs는 투사체를 다른 스레드에서 움직일 수 있다. 그때도 메인 스레드에서 부르게 한다. */
        @Override
        public ThreadSafetyLevel getThreadSafetyLevel() {
            return ThreadSafetyLevel.SYNC_ONLY;
        }

        @Override
        public SkillResult cast(SkillMetadata metadata) {
            SkillCast cast = castOf(metadata);
            // 몬스터가 쓰거나 /mm test로 부르면 스킬 레벨과 수치를 알 수 없다
            if (cast == null) return SkillResult.CONDITION_FAILED;
            List<LivingEntity> targets = new ArrayList<>();
            if (metadata.getEntityTargets() != null) {
                for (AbstractEntity target : metadata.getEntityTargets()) {
                    if (target.getBukkitEntity() instanceof LivingEntity living) targets.add(living);
                }
            }
            AbstractLocation rawOrigin = metadata.getOrigin();
            Location origin = rawOrigin == null ? null : BukkitAdapter.adapt(rawOrigin);
            if (!cast.active()) return SkillResult.CONDITION_FAILED;
            try {
                action.run(cast, new Params(cast, key -> config.getString(key, null)), targets, origin);
            } catch (IllegalArgumentException e) {
                actions.warnOnce(cast, e.getMessage());
            }
            return SkillResult.SUCCESS;
        }
    }
}
