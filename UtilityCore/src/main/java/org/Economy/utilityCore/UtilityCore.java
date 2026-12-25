package org.Economy.utilityCore;

import org.Economy.utilityCore.Listener.OreScannerListener;
import org.Economy.utilityCore.Listener.RandomBoxListener;
import org.Economy.utilityCore.Listener.ReturnTicketListener;
import org.Economy.utilityCore.Listener.UtilityEventListener;
import org.Economy.utilityCore.command.UtilityCommand;
import org.Economy.utilityCore.command.RandomBoxCommand;
import org.Economy.utilityCore.commandblacks.CommandBlockCommand;
import org.Economy.utilityCore.commandblacks.CommandBlockListener;
import org.Economy.utilityCore.commandblacks.CommandBlockManager;
import org.Economy.utilityCore.manager.RandomBoxManager;
import org.Economy.utilityCore.manager.RandomBoxBlockManager;
import org.Economy.utilityCore.manager.RandomBoxSpinManager;
import org.Economy.utilityCore.nbtenchant.EnchantCommand;
import org.Economy.utilityCore.nbtenchant.listener.CombatEnchantListener;
import org.Economy.utilityCore.nbtenchant.listener.EnchantAnvilListener;
import org.Economy.utilityCore.nbtenchant.listener.EnchantListener;
import org.Economy.utilityCore.nbtenchant.manager.EnchantManager;
import org.Economy.utilityCore.nbtenchant.task.PassiveEnchantTask;

// 도감 시스템 패키지 임포트
import org.Economy.utilityCore.itembook.command.ItemBookCommand;
import org.Economy.utilityCore.itembook.command.RewardTableCommand;
import org.Economy.utilityCore.itembook.listener.ItemBookListener;
import org.Economy.utilityCore.itembook.manager.ItemBookManager;
import org.Economy.utilityCore.itembook.manager.ItemBookSettingsManager;
import org.Economy.utilityCore.itembook.manager.RewardTableManager;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.Objects;
import java.util.function.Predicate;

public final class UtilityCore extends JavaPlugin {

    // 서버 종료 시 데이터를 저장하기 위해 전역 변수로 선언
    private ItemBookManager itemBookManager;
    private RewardTableManager rewardTableManager;
    private RandomBoxSpinManager randomBoxSpinManager;
    private EnchantAnvilListener anvilListener;
    private EnchantManager enchantManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getLogger().info("유틸리티 시스템 시작");

        this.enchantManager = new EnchantManager(this);
        this.anvilListener = new EnchantAnvilListener(enchantManager, this);
        Objects.requireNonNull(getCommand("인챈트")).setExecutor(new EnchantCommand(enchantManager,anvilListener));

        UtilitySettings settings = new UtilitySettings(this, enchantManager);
        UtilityCommand utilityCmd = new UtilityCommand(this, settings);
        Objects.requireNonNull(getCommand("보호권지급")).setExecutor(utilityCmd);
        Objects.requireNonNull(getCommand("스폰설정")).setExecutor(utilityCmd);
        Objects.requireNonNull(getCommand("고정부활설정")).setExecutor(utilityCmd);
        Objects.requireNonNull(getCommand("귀환권지급")).setExecutor(utilityCmd);

        RandomBoxManager randomBoxManager = new RandomBoxManager(this);
        RandomBoxBlockManager randomBoxBlockManager = new RandomBoxBlockManager(this);
        this.randomBoxSpinManager = new RandomBoxSpinManager(this, randomBoxManager);

        Objects.requireNonNull(getCommand("랜덤상자")).setExecutor(new RandomBoxCommand(randomBoxManager, randomBoxBlockManager));

        getServer().getPluginManager().registerEvents(
                new RandomBoxListener(randomBoxManager, randomBoxBlockManager, randomBoxSpinManager), this);

        Predicate<Player> canTravel = player -> true;
        getServer().getPluginManager().registerEvents(new EnchantListener(enchantManager, this), this);
        // RpgStat 클래스를 쓰는 리스너라서 플러그인이 있을 때만 불러온다
        if (getServer().getPluginManager().isPluginEnabled("RpgStat")) {
            canTravel = CombatEnchantListener.register(this, enchantManager)::canTravel;
        } else {
            getLogger().warning("RpgStat이 없어서 공격력, 체력, 공명 같은 전투 인챈트가 작동하지 않습니다.");
        }
        getServer().getPluginManager().registerEvents(new UtilityEventListener(this, settings), this);
        getServer().getPluginManager().registerEvents(new ReturnTicketListener(this, settings, canTravel), this);
        getServer().getPluginManager().registerEvents(anvilListener, this);
        getServer().getScheduler().runTaskTimer(this, new PassiveEnchantTask(enchantManager, this), 20L, 20L);

        // =========================================
        // [ 도감 시스템 및 보상 테이블 초기화 ]
        // =========================================

        // 매니저 객체
        this.rewardTableManager = new RewardTableManager(this);
        this.itemBookManager = new ItemBookManager(this, rewardTableManager);
        ItemBookSettingsManager itemBookSettingsManager = new ItemBookSettingsManager(this, itemBookManager, rewardTableManager);

        //명령어 등록
        Objects.requireNonNull(getCommand("도감")).setExecutor(new ItemBookCommand(itemBookManager, itemBookSettingsManager));
        Objects.requireNonNull(getCommand("보상테이블")).setExecutor(new RewardTableCommand(rewardTableManager));

        //  통합 리스너 등록
        getServer().getPluginManager().registerEvents(
                new ItemBookListener(this, itemBookManager, itemBookSettingsManager, rewardTableManager), this);
        for (org.bukkit.entity.Player p : getServer().getOnlinePlayers()) {
            enchantManager.refreshPlayer(p);
        }

        //커맨드 블럭 시스템
        CommandBlockManager commandBlockManager = new CommandBlockManager(this);
        getCommand("명령어블럭").setExecutor(new CommandBlockCommand(commandBlockManager));
        getServer().getPluginManager().registerEvents(new CommandBlockListener(commandBlockManager), this);
        Objects.requireNonNull(getCommand("탐지기지급")).setExecutor(utilityCmd);
        getServer().getPluginManager().registerEvents(new OreScannerListener(this, settings), this);

        // RpgCore 클래스를 쓰므로 플러그인이 있을 때만 불러온다
        if (getServer().getPluginManager().isPluginEnabled("RpgCore")) {
            new SettingsHook(this, randomBoxManager, rewardTableManager, itemBookManager, itemBookSettingsManager).register(settings);
        }
    }


    @Override
    public void onDisable() {
        if (randomBoxSpinManager != null) {
            randomBoxSpinManager.shutdown();
        }
        if (anvilListener != null) {
            anvilListener.shutdown();
        }
        // 서버 종료 또는 리로드 시 도감 데이터 안전하게 저장
        if (itemBookManager != null) {
            itemBookManager.save();
        }
        // RewardTableManager는 내용이 변경될 때마다 자동 저장되므로 추가 호출 생략 가능
        ItemGiver.setMailbox(null);

        getLogger().info("유틸리티 시스템 종료");
    }

    /** RpgItem이 룬의 인챈트를 붙일 때 쓴다. */
    public EnchantManager getEnchantManager() {
        return enchantManager;
    }
}
