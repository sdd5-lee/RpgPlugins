package org.farmPlugin.teamPlugin;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TeamCommand implements CommandExecutor, TabCompleter {

    // ==========================================
    // [공통] 탭(Tab) 자동 완성 명령어 목록
    // ==========================================
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        List<String> commands = new ArrayList<>();

        if (args.length == 1) {
            commands.add("도움말");
            commands.add("목록");
            commands.add("생성");
            commands.add("참여");
            commands.add("나가기");
            commands.add("해체");
            commands.add("초대");
            commands.add("추방");
            commands.add("이름변경");
            commands.add("팀장주기");

            if (sender.isOp()) {
                commands.add("해제");
                commands.add("지정");
                commands.add("변경");

                commands.add("티피");
            }
            StringUtil.copyPartialMatches(args[0], commands, completions);
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (sub.equals("참여") || (sender.isOp() && (sub.equals("해제") || sub.equals("지정") || sub.equals("변경")|| sub.equals("티피")))) {
                for (Team t : TeamManager.getAllTeams()) {
                    commands.add(t.getName());
                }
                StringUtil.copyPartialMatches(args[1], commands, completions);
            } else if (sub.equals("초대") || sub.equals("추방") || sub.equals("팀장주기")) {
                return null;
            }
        }
        Collections.sort(completions);
        return completions;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }

        Player p = (Player) sender;
        Team myTeam = TeamManager.getPlayerTeam(p);

        if (command.getName().equalsIgnoreCase("팀")) {

            // ==========================================
            // [일반] /팀 (내 팀 정보 보기)
            // ==========================================
            if (args.length == 0) {
                if (myTeam == null) {
                    p.sendMessage("§c당신은 현재 속한 팀이 없습니다.");
                    sendHelpMessage(p);
                    return true;
                }
                p.sendMessage("§e=== [ " + myTeam.getName() + " ] ===");
                p.sendMessage("§6팀장 : §f" + myTeam.getLeader());
                for (String member : myTeam.getMembers()) {
                    if (member.equals(myTeam.getLeader())) continue;
                    p.sendMessage("§a팀원 : §f" + member);
                }
                return true;
            }

            // ==========================================
            // ⭐ Switch 문으로 리팩토링된 메인 분기점
            // ==========================================
            String sub = args[0].toLowerCase();

            switch (sub) {
                case "도움말":
                    sendHelpMessage(p);
                    return true;

                case "목록":
                    List<Team> allTeams = TeamManager.getAllTeams();
                    if (allTeams.isEmpty()) {
                        p.sendMessage("§c현재 생성된 팀이 없습니다.");
                        return true;
                    }
                    p.sendMessage("§e=== [ 서버 팀 목록 ] ===");
                    for (Team t : allTeams) {
                        p.sendMessage("§f- §a" + t.getName() + " §7(팀장: " + t.getLeader() + ", 인원: " + t.getMembers().size() + "명)");
                    }
                    return true;

                case "생성":
                    if (args.length < 2) { sendHelpMessage(p); return true; }
                    if (myTeam != null) {
                        p.sendMessage("§c이미 팀에 속해 있습니다. 먼저 팀을 나가주세요.");
                        return true;
                    }
                    if (TeamManager.getTeamByName(args[1]) != null) {
                        p.sendMessage("§c이미 존재하는 팀 이름입니다.");
                        return true;
                    }
                    Team newTeam = new Team(args[1], p.getName());
                    TeamManager.createTeam(newTeam);
                    p.sendMessage("§a팀 §e[" + args[1] + "]§a을(를) 생성했습니다!");
                    return true;

                case "나가기":
                    if (myTeam == null) {
                        p.sendMessage("§c속한 팀이 없습니다.");
                        return true;
                    }
                    if (myTeam.getLeader().equals(p.getName())) {
                        p.sendMessage("§c팀장은 팀을 나갈 수 없습니다. 팀장을 위임하거나 팀을 해체하세요.");
                        return true;
                    }
                    TeamManager.leaveTeam(myTeam, p);
                    p.sendMessage("§e[" + myTeam.getName() + "] §a팀에서 나왔습니다.");
                    broadcastToTeam(myTeam, "§c" + p.getName() + "님이 팀을 나갔습니다.");
                    return true;

                // 💡 새롭게 추가된 치명적 에러 해결용: 일반 유저 팀장용 해체 기능
                case "해체":
                    if (myTeam == null) {
                        p.sendMessage("§c속한 팀이 없습니다.");
                        return true;
                    }
                    if (!myTeam.getLeader().equals(p.getName())) {
                        p.sendMessage("§c팀장만 자신의 팀을 해체할 수 있습니다.");
                        return true;
                    }
                    broadcastToTeam(myTeam, "§c팀장님이 팀을 해체하여 팀이 사라졌습니다.");
                    TeamManager.disbandTeam(myTeam);
                    return true;

                case "이름변경":
                    if (args.length < 2) { sendHelpMessage(p); return true; }
                    if (myTeam == null || !myTeam.getLeader().equals(p.getName())) {
                        p.sendMessage("§c팀장만 사용할 수 있습니다.");
                        return true;
                    }
                    if (TeamManager.getTeamByName(args[1]) != null) {
                        p.sendMessage("§c이미 존재하는 팀 이름입니다.");
                        return true;
                    }
                    String oldName = myTeam.getName();
                    TeamManager.renameTeam(myTeam, args[1]);
                    broadcastToTeam(myTeam, "§a팀 이름이 §e[" + oldName + "]§a에서 §e[" + args[1] + "]§a(으)로 변경되었습니다.");
                    return true;

                case "초대":
                    if (args.length < 2) { sendHelpMessage(p); return true; }
                    if (myTeam == null || !myTeam.getLeader().equals(p.getName())) {
                        p.sendMessage("§c팀장만 초대할 수 있습니다.");
                        return true;
                    }
                    Player targetInvite = Bukkit.getPlayer(args[1]);
                    if (targetInvite == null) {
                        p.sendMessage("§c해당 플레이어를 찾을 수 없습니다.");
                        return true;
                    }
                    myTeam.invite(targetInvite.getName());
                    broadcastToTeam(myTeam, "§e[" + myTeam.getName() + "] §a팀장님이 §f" + targetInvite.getName() + "§a님을 팀에 초대했습니다!");
                    targetInvite.sendMessage("§e[" + myTeam.getName() + "] §a팀에서 당신을 초대했습니다. §f/팀 참여 " + myTeam.getName());
                    return true;

                case "참여":
                    if (args.length < 2) { sendHelpMessage(p); return true; }
                    if (myTeam != null) {
                        p.sendMessage("§c이미 팀에 속해 있습니다.");
                        return true;
                    }
                    Team targetTeam = TeamManager.getTeamByName(args[1]);
                    if (targetTeam == null || !targetTeam.isInvited(p.getName())) {
                        p.sendMessage("§c해당 팀이 존재하지 않거나, 초대받지 않았습니다.");
                        return true;
                    }
                    targetTeam.removeInvite(p.getName());
                    TeamManager.joinTeam(targetTeam, p);
                    p.sendMessage("§e[" + targetTeam.getName() + "] §a팀에 합류했습니다!");
                    broadcastToTeam(targetTeam, "§e[" + targetTeam.getName() + "] §f" + p.getName() + "§a님이 팀에 합류했습니다!");
                    return true;

                case "추방":
                    if (args.length < 2) { sendHelpMessage(p); return true; }
                    if (myTeam == null || !myTeam.getLeader().equals(p.getName())) {
                        p.sendMessage("§c팀장만 추방할 수 있습니다.");
                        return true;
                    }
                    Player targetKick = Bukkit.getPlayer(args[1]);
                    if (targetKick == null || !myTeam.getMembers().contains(targetKick.getName())) {
                        p.sendMessage("§c해당 플레이어는 접속 중이 아니거나 우리 팀이 아닙니다.");
                        return true;
                    }
                    if (targetKick.equals(p)) {
                        p.sendMessage("§c자기 자신을 추방할 수 없습니다.");
                        return true;
                    }
                    TeamManager.leaveTeam(myTeam, targetKick);
                    broadcastToTeam(myTeam, "§c팀장님이 " + targetKick.getName() + "님을 팀에서 추방했습니다.");
                    targetKick.sendMessage("§c당신은 팀에서 추방되었습니다.");
                    return true;

                case "팀장주기":
                    if (args.length < 2) { sendHelpMessage(p); return true; }
                    if (myTeam == null || !myTeam.getLeader().equals(p.getName())) {
                        p.sendMessage("§c팀장만 권한을 위임할 수 있습니다.");
                        return true;
                    }
                    Player targetLeader = Bukkit.getPlayer(args[1]);
                    if (targetLeader == null || !myTeam.getMembers().contains(targetLeader.getName())) {
                        p.sendMessage("§c우리 팀원을 찾을 수 없거나 오프라인 상태입니다.");
                        return true;
                    }
                    myTeam.setLeader(targetLeader.getName());
                    broadcastToTeam(myTeam, "§a이제 §f" + targetLeader.getName() + "§a님이 새로운 팀장입니다!");
                    return true;

                // ==========================================
                // [어드민] 관리자 전용 명령어 구역
                // ==========================================
                case "해제":
                    if (!p.isOp()) { sendHelpMessage(p); return true; }
                    if (args.length < 2) { sendHelpMessage(p); return true; }
                    Team targetDisband = TeamManager.getTeamByName(args[1]);
                    if (targetDisband == null) {
                        p.sendMessage("§c존재하지 않는 팀입니다.");
                        return true;
                    }
                    broadcastToTeam(targetDisband, "§c관리자 권한으로 팀이 강제 해체되었습니다.");
                    TeamManager.disbandTeam(targetDisband);
                    p.sendMessage("§a관리자 권한으로 §e[" + args[1] + "] §a팀을 강제 해체했습니다.");
                    return true;

                case "지정":
                    if (!p.isOp()) { sendHelpMessage(p); return true; }
                    if (args.length < 3) { sendHelpMessage(p); return true; }
                    Team targetAssignTeam = TeamManager.getTeamByName(args[1]);
                    Player targetPlayer = Bukkit.getPlayer(args[2]);
                    if (targetAssignTeam == null || targetPlayer == null) {
                        p.sendMessage("§c팀이나 플레이어를 찾을 수 없습니다.");
                        return true;
                    }
                    Team currentTeam = TeamManager.getPlayerTeam(targetPlayer);
                    if (currentTeam != null) {
                        TeamManager.leaveTeam(currentTeam, targetPlayer);
                    }
                    TeamManager.joinTeam(targetAssignTeam, targetPlayer);
                    p.sendMessage("§a관리자 권한으로 " + targetPlayer.getName() + "님을 §e[" + targetAssignTeam.getName() + "]§a팀에 넣었습니다.");
                    return true;

                case "변경":
                    if (!p.isOp()) { sendHelpMessage(p); return true; }
                    if (args.length < 4) { sendHelpMessage(p); return true; }
                    Team oldTeamTarget = TeamManager.getTeamByName(args[1]);
                    Team newTeamTarget = TeamManager.getTeamByName(args[2]);
                    Player targetMove = Bukkit.getPlayer(args[3]);

                    if (oldTeamTarget == null || newTeamTarget == null || targetMove == null || !oldTeamTarget.getMembers().contains(targetMove.getName())) {
                        p.sendMessage("§c정보가 잘못되었습니다. 대상을 확인해주세요.");
                        return true;
                    }
                    TeamManager.leaveTeam(oldTeamTarget, targetMove);
                    TeamManager.joinTeam(newTeamTarget, targetMove);
                    p.sendMessage("§a관리자 권한으로 " + targetMove.getName() + "님을 §e" + oldTeamTarget.getName() + "§a에서 §e" + newTeamTarget.getName() + "§a(으)로 이동시켰습니다.");
                    return true;
                case "티피":
                    if (!p.isOp()) { sendHelpMessage(p); return true; }
                    if (args.length < 2) {
                        p.sendMessage("§c사용법: /팀 티피 <팀이름>");
                        return true;
                    }
                    Team tpTarget = TeamManager.getTeamByName(args[1]);
                    if (tpTarget == null) {
                        p.sendMessage("§c존재하지 않는 팀입니다: " + args[1]);
                        return true;
                    }
                    int teleportCount = 0;
                    for (String memberName : tpTarget.getMembers()) {
                        Player memberPlayer = Bukkit.getPlayer(memberName);
                        if (memberPlayer != null && memberPlayer.isOnline() && !memberPlayer.equals(p)) {
                            memberPlayer.teleport(p.getLocation());
                            memberPlayer.sendMessage("§e[관리자] §a운영자에 의해 텔레포트되었습니다.");
                            teleportCount++;
                        }
                    }
                    p.sendMessage("§a§e[" + tpTarget.getName() + "] §a팀원 §f" + teleportCount + "명§a을 소환했습니다.");
                    return true;
                default:
                    sendHelpMessage(p);
                    return true;
            }
        }
        return false;
    }

    // ==========================================
    // [공통] 팀원 전체에게 일괄 메시지 전송 함수
    // ==========================================
    private void broadcastToTeam(Team team, String message) {
        for (String memberName : team.getMembers()) {
            Player memberPlayer = Bukkit.getPlayer(memberName);

            if (memberPlayer != null) {
                memberPlayer.sendMessage(message);
            }
        }
    }

    // ==========================================
    // [공통] 명령어 도움말 출력 로직
    // ==========================================
    private void sendHelpMessage(Player p) {
        p.sendMessage("§e=== [ 팀 관리 명령어 목록 ] ===");
        p.sendMessage("§a/팀 §f- 내 팀 정보 보기");
        p.sendMessage("§a/팀 목록 §f- 서버에 생성된 팀 목록 보기");
        p.sendMessage("§a/팀 도움말 §f- 명령어 목록 보기");
        p.sendMessage("§a/팀 생성 [이름] §f- 새로운 팀 생성");
        p.sendMessage("§a/팀 참여 [이름] §f- 초대받은 팀에 합류");
        p.sendMessage("§a/팀 나가기 §f- 현재 속한 팀에서 탈퇴");
        p.sendMessage("§a/팀 해체 §f- (팀장) 자신의 팀을 해체"); // 💡 추가됨!
        p.sendMessage("§6/팀 초대 [닉네임] §f- (팀장) 팀원 초대");
        p.sendMessage("§6/팀 추방 [닉네임] §f- (팀장) 팀원 추방");
        p.sendMessage("§6/팀 이름변경 [새이름] §f- (팀장) 팀 이름 변경");
        p.sendMessage("§6/팀 팀장주기 [닉네임] §f- (팀장) 팀장 권한 위임");

        if (p.isOp()) {
            p.sendMessage("§c=== [ 관리자 전용 명령어 ] ===");
            p.sendMessage("§c/팀 해제 [팀이름] §f- (어드민) 특정 팀 강제 해체");
            p.sendMessage("§c/팀 지정 [팀이름] [닉네임] §f- 유저를 팀에 강제 배정");
            p.sendMessage("§c/팀 변경 [기존팀] [새팀] [닉네임] §f- 유저 강제 이동");
            p.sendMessage("§c/팀 변경 [팀] §f- 팀에 속한 유저 전체 티피");
        }
    }
}