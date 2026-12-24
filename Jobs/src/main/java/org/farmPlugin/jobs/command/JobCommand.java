package org.farmPlugin.jobs.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.jobs.config.GimmickManager;
import org.farmPlugin.jobs.jobList.JobTier;
import org.farmPlugin.jobs.jobList.JobType;
import org.farmPlugin.jobs.jobdata.PlayerJobData;
import org.farmPlugin.jobs.jobdata.JobDataManager;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public class JobCommand implements CommandExecutor, TabCompleter {
    private final JobDataManager dataManager;
    private final GimmickManager gimmickManager;
    private final JavaPlugin plugin;
    private final NamespacedKey jobTicketKey;
    private final NamespacedKey promotionTicketKey;

    public JobCommand(JavaPlugin plugin, JobDataManager dataManager, GimmickManager gimmickManager) {
        this.plugin = plugin;
        this.dataManager = dataManager;
        this.gimmickManager = gimmickManager;
        this.jobTicketKey = new NamespacedKey(plugin, "job_ticket");
        this.promotionTicketKey = new NamespacedKey(plugin, "promotion_ticket");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {

        Player player = (sender instanceof Player) ? (Player) sender : null;

        if (args.length == 0 || args[0].equalsIgnoreCase("도움말")) {
            sendHelpMessage(sender, label);
            return true;
        }

        String subCommand = args[0].toLowerCase();

        switch (subCommand){
            // ================= [ 일반 유저 공용 명령어 ] =================
            case "정보":
                if (player == null) return onlyPlayer(sender);
                PlayerJobData infoData = dataManager.getJobData(player.getUniqueId());
                if (infoData == null || infoData.getCurrentJob() == null){
                    sender.sendMessage("§c당신은 현재 직업이 없습니다. 전직서를 통해 직업을 선택해주세요!");
                } else {
                    JobType currentJob = infoData.getCurrentJob();
                    JobTier currentTier = infoData.getCurrentTier();

                    // 1. 기초 확률 세팅 (config.yml 기준 기본 15%, 럭키박스 5%)
                    double baseDropChance = 15.0;
                    double baseBoxChance = 5.0;
                    double baseQualityChance = 15.0;

                    double tierBonus = currentTier.getBonusChance();

                    // 2. 직업별 특수 배율 적용 (농부/낚시꾼=1.0, 광부/모험가/건축가=1.5)
                    double jobMultiplier = 1.0;
                    if (currentJob == JobType.MINER || currentJob == JobType.ADVENTURER||currentJob == JobType.ARCHITECT) {
                        jobMultiplier = 1.5;
                    }

                    // 3. 최종 확률 계산
                    double finalDropChance = baseDropChance * (1.0 + tierBonus) * jobMultiplier;
                    double finalBoxChance = baseBoxChance * (1.0 + (tierBonus / 2.0));
                    double finalQualityChance = baseQualityChance * (1.0 + tierBonus);

                    // 4. 화려한 상태창 UI 출력
                    sender.sendMessage(" ");
                    sender.sendMessage("§6§l[ 📊 내 직업 정보 ]");
                    sender.sendMessage("§f현재 직업 : §e" + currentJob.getName());
                    sender.sendMessage("§f현재 등급 : §b" + currentTier.getName());
                    sender.sendMessage("§8---------------------------------");
                    sender.sendMessage("§a[ ✨ 현재 적용 중인 패시브 확률 ]");

                    sender.sendMessage(String.format("§f▶ 직업 아이템 획득 확률 : §d%.1f%%", finalDropChance));
                    sender.sendMessage(String.format("§f▶ 럭키박스(수정상자) 획득 확률 : §b%.1f%%", finalBoxChance));

                    if (currentJob == JobType.FARMER) {
                        sender.sendMessage(String.format("§f▶ 고품질 작물(은/금/다이아) 획득 확률 : §e%.1f%%", finalQualityChance));
                    } else if (currentJob == JobType.FISHERMAN) {
                        sender.sendMessage(String.format("§f▶ 영구 행운(Luck) 보너스 스탯 : §a+%.1f", (tierBonus * 10.0)));
                        sender.sendMessage(String.format("§f▶ 생선 판매 가격 증가 : §e%.1f배", (1.0 + tierBonus)));
                    }

                    sender.sendMessage("§8---------------------------------");
                    sender.sendMessage("§7※ 희귀 타겟(다이아몬드, 환술사 등)은");
                    sender.sendMessage("§7   아이템 획득 확률이 §e2배§7로 적용됩니다.");
                    sender.sendMessage(" ");
                }
                break;

            case "목록":
                sender.sendMessage("§e====== [직업 목록] ======");
                for (JobType type : JobType.values()) {
                    sender.sendMessage("§6" + type.getName() + " §7: " + type.getDescription());
                }
                break;

            // ================= [ 개인 타겟팅 / 관리자 전용 명령어 ] =================
            case "전직":
                if (player == null) return onlyPlayer(sender);
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 2){
                    sender.sendMessage("§c사용법: /" + label + " 전직 [직업명]");
                    return true;
                }
                JobType targetType = matchJob(args[1]);
                if (targetType == null){
                    sender.sendMessage("§c존재하지 않는 직업입니다");
                    return true;
                }
                dataManager.createOrUpdateJob(player.getUniqueId(), targetType);
                sender.sendMessage("§a성공적으로 §e" + targetType.getName() + "§a(으)로 전직하였습니다. (관리자 권한)");

                new org.farmPlugin.jobs.listener.JobPassiveListener(dataManager, gimmickManager).updateFishermanLuck(player);
                break;

            case "승급":
                if (player == null) return onlyPlayer(sender);
                if (!sender.isOp()) return noPermission(sender);

                PlayerJobData promoteData = dataManager.getJobData(player.getUniqueId());
                if (promoteData == null || promoteData.getCurrentJob() == null){
                    sender.sendMessage("§c직업이 없습니다.");
                    return true;
                }
                Optional<JobTier> nextTier = promoteData.getCurrentTier().next();
                if (nextTier.isPresent()) {
                    promoteData.setCurrentTier(nextTier.get());
                    sender.sendMessage("§a축하합니다! §e" + nextTier.get().getName() + "§a 티어로 승급했습니다!");

                    String tierName = nextTier.get().name().toLowerCase();
                    String jobName = promoteData.getCurrentJob().name().toLowerCase();
                    String boxId = "kubejs:box_" + jobName + "_" + tierName;
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "minecraft:give " + player.getName() + " " + boxId + " 1");

                    new org.farmPlugin.jobs.listener.JobPassiveListener(dataManager, gimmickManager).updateFishermanLuck(player);
                } else {
                    sender.sendMessage("§c이미 최고 티어입니다.");
                }
                break;

            // ================= [ 타겟 지정형 / 콘솔 호환 명령어 ] =================
            case "강제승급":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 2){
                    sender.sendMessage("§c사용법: /" + label + " 강제승급 [닉네임]");
                    return true;
                }

                Player target = Bukkit.getPlayer(args[1]);
                if (target == null) {
                    sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
                    return true;
                }
                PlayerJobData pData = dataManager.getJobData(target.getUniqueId());

                if (pData == null || pData.getCurrentJob() == null) {
                    sender.sendMessage("§c해당 유저는 직업이 없습니다.");
                    return true;
                }

                Optional<JobTier> targetNextTier = pData.getCurrentTier().next();
                if (targetNextTier.isPresent()) {
                    pData.setCurrentTier(targetNextTier.get());
                    sender.sendMessage("§a" + target.getName() + " 유저를 강제로 다음 티어로 승급시켰습니다.");

                    new org.farmPlugin.jobs.listener.JobPassiveListener(dataManager, gimmickManager).updateFishermanLuck(target);
                } else {
                    sender.sendMessage("§c해당 유저는 이미 최고 티어입니다.");
                }
                break;

            case "변경":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 3) {
                    sender.sendMessage("§c사용법: /" + label + " 변경 [닉네임] [변경할직업명]");
                    return true;
                }

                Player cPlayer = Bukkit.getPlayer(args[1]);
                JobType cType = matchJob(args[2]);
                if (cPlayer == null || cType == null) {
                    sender.sendMessage("§c플레이어 닉네임이나 직업 정보 입력이 잘못되었습니다.");
                    return true;
                }

                PlayerJobData cData = dataManager.getJobData(cPlayer.getUniqueId());
                if (cData != null) {
                    cData.updateJob(cType);
                    sender.sendMessage("§a" + cPlayer.getName() + "의 직업을 " + cType.getName() + "(으)로 초기화 및 변경했습니다.");

                    new org.farmPlugin.jobs.listener.JobPassiveListener(dataManager, gimmickManager).updateFishermanLuck(cPlayer);
                } else {
                    sender.sendMessage("§c해당 플레이어의 직업 데이터가 없습니다.");
                }
                break;

            case "전직서지급":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 3) {
                    sender.sendMessage("§c사용법: /" + label + " 전직서지급 [닉네임] [직업명]");
                    return true;
                }
                Player ticketTarget = Bukkit.getPlayer(args[1]);
                JobType ticketJob = matchJob(args[2]);
                if (ticketTarget == null || ticketJob == null) {
                    sender.sendMessage("§c플레이어 닉네임이나 직업 정보 입력이 잘못되었습니다.");
                    return true;
                }
                ItemStack jobTicket = new ItemStack(Material.BOOK);
                ItemMeta jobMeta = jobTicket.getItemMeta();
                jobMeta.setDisplayName("§e[전직서] " + ticketJob.getName());
                jobMeta.setLore(Collections.singletonList("§7우클릭하여 " + ticketJob.getName() + "(으)로 전직합니다."));
                jobMeta.getPersistentDataContainer().set(jobTicketKey, PersistentDataType.STRING, ticketJob.name());
                jobTicket.setItemMeta(jobMeta);
                ticketTarget.getInventory().addItem(jobTicket);
                sender.sendMessage("§a" + ticketTarget.getName() + "에게 §e" + ticketJob.getName() + " 전직서§a를 지급했습니다.");
                break;

            case "승급서지급":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 2) {
                    sender.sendMessage("§c사용법: /" + label + " 승급서지급 [닉네임]");
                    return true;
                }
                Player promoTarget = Bukkit.getPlayer(args[1]);
                if (promoTarget == null) {
                    sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
                    return true;
                }
                ItemStack promoTicket = new ItemStack(Material.BOOK);
                ItemMeta promoMeta = promoTicket.getItemMeta();
                promoMeta.setDisplayName("§b[승급서]");
                promoMeta.setLore(Collections.singletonList("§7우클릭하여 다음 티어로 승급합니다."));
                promoMeta.getPersistentDataContainer().set(promotionTicketKey, PersistentDataType.STRING, "true");
                promoTicket.setItemMeta(promoMeta);
                promoTarget.getInventory().addItem(promoTicket);
                sender.sendMessage("§a" + promoTarget.getName() + "에게 §b승급서§a를 지급했습니다.");
                break;

            // ================= [ 시스템 전용 명령어 (대어 정산 연동) ] =================
            case "대어정산":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 3) {
                    sender.sendMessage("§c사용법: /" + label + " 대어정산 [닉네임] [기본금액]");
                    return true;
                }

                Player fishTarget = Bukkit.getPlayer(args[1]);
                if (fishTarget == null) {
                    sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
                    return true;
                }

                double baseMoney = 0;
                try {
                    baseMoney = Double.parseDouble(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage("§c금액은 숫자로 입력해야 합니다.");
                    return true;
                }

                double multiplier = 1.0;
                PlayerJobData targetJobData = dataManager.getJobData(fishTarget.getUniqueId());

                if (targetJobData != null && targetJobData.getCurrentJob() == JobType.FISHERMAN) {
                    multiplier += targetJobData.getCurrentTier().getBonusChance();
                }

                int finalMoney = (int) Math.floor(baseMoney * multiplier);

                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "돈 주기 " + fishTarget.getName() + " " + finalMoney);

                if (multiplier > 1.0) {
                    fishTarget.sendMessage("§a✔ 정산 금액: §e+" + finalMoney + "원 §7(어부 보너스 x" + String.format("%.2f", multiplier) + " 적용)");
                } else {
                    fishTarget.sendMessage("§a✔ 정산 금액: §e+" + finalMoney + "원");
                }
                break;

            case "리로드":
                if (!sender.isOp()) return noPermission(sender);
                gimmickManager.loadGimmicks(plugin);
                sender.sendMessage("§a[JobPlugin] config.yml 기믹 설정들을 성공적으로 리로드했습니다.");
                break;
            default:
                sendHelpMessage(sender, label);
                break;
        }
        return true;
    }

    private void sendHelpMessage(CommandSender sender, String label) {
        sender.sendMessage("§e============= §a§l[ 직업 시스템 명령어 ] §e=============");
        sender.sendMessage("§f/" + label + " 도움말 §7- 직업 명령어 목록을 보여줍니다.");
        sender.sendMessage("§f/" + label + " 정보 §7- 내 현재 직업 정보를 확인합니다.");
        sender.sendMessage("§f/" + label + " 목록 §7- 전체 직업 종류를 확인합니다.");
        if (sender.isOp()) {
            sender.sendMessage("§c/" + label + " 전직 [직업명] §7- (관리자용) 내 직업을 전직합니다.");
            sender.sendMessage("§c/" + label + " 승급 §7- (관리자용) 내 직업을 강제 승급합니다.");
            sender.sendMessage("§c/" + label + " 강제승급 [닉네임] §7- 타인을 강제 승급시킵니다.");
            sender.sendMessage("§c/" + label + " 변경 [닉네임] [직업명] §7- 타인의 직업을 초기화하고 변경합니다.");
            sender.sendMessage("§c/" + label + " 리로드 §7- 콘피그(config.yml) 설정을 새로고침합니다.");
            sender.sendMessage("§c/" + label + " 전직서지급 [닉네임] [직업명] §7- 전직서를 지급합니다.");
            sender.sendMessage("§c/" + label + " 승급서지급 [닉네임] §7- 승급서를 지급합니다.");
            sender.sendMessage("§c/" + label + " 대어정산 [닉네임] [금액] §7- (시스템용) 어부 보너스를 적용해 물고기를 정산합니다.");
        }
        sender.sendMessage("§e=================================================");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            List<String> subCommands = new ArrayList<>(Arrays.asList("도움말", "정보", "목록"));
            if (sender.isOp()) {
                subCommands.addAll(Arrays.asList("전직", "승급", "강제승급", "변경", "리로드", "전직서지급", "승급서지급", "대어정산"));
            }

            String currentArg = args[0].toLowerCase();
            for (String sub : subCommands) {
                if (sub.startsWith(currentArg)) completions.add(sub);
            }
        }
        else if (args.length == 2) {
            String subCommand = args[0].toLowerCase();
            String currentArg = args[1].toUpperCase();

            if (sender.isOp()) {
                if (subCommand.equals("전직")) {
                    for (JobType type : JobType.values()) {
                        String jobName = type.getName().toLowerCase();
                        if (jobName.startsWith(currentArg.toLowerCase())) completions.add(jobName);
                    }
                }
                else if (subCommand.equals("변경") || subCommand.equals("강제승급") ||
                        subCommand.equals("전직서지급") || subCommand.equals("승급서지급") || subCommand.equals("대어정산")) {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (p.getName().toLowerCase().startsWith(currentArg.toLowerCase())) completions.add(p.getName());
                    }
                }
            }
        }
        else if (args.length == 3 && sender.isOp()) {
            String subCommand = args[0].toLowerCase();
            String currentArg = args[2].toUpperCase();

            if (subCommand.equals("변경") || subCommand.equals("전직서지급")) {
                for (JobType type : JobType.values()) {
                    String jobName = type.name().toLowerCase();
                    if (jobName.startsWith(currentArg.toLowerCase())) completions.add(jobName);
                }
            }
        }

        return completions;
    }

    private boolean noPermission(CommandSender sender) {
        sender.sendMessage("§c당신은 이 명령어를 사용할 수 없습니다.");
        return true;
    }

    private boolean onlyPlayer(CommandSender sender) {
        sender.sendMessage("§c이 명령어는 인게임 내에서 플레이어만 사용할 수 있습니다.");
        return true;
    }

    private JobType matchJob(String input) {
        for (JobType type : JobType.values()) {
            if (type.name().equalsIgnoreCase(input) || type.getName().equals(input)) {
                return type;
            }
        }
        return null;
    }
}