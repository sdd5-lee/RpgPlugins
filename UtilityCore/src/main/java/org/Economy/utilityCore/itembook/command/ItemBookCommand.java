package org.Economy.utilityCore.itembook.command;

import org.Economy.utilityCore.ItemGiver;
import org.Economy.utilityCore.itembook.manager.ItemBookManager;
import org.Economy.utilityCore.itembook.manager.ItemBookSettingsManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ItemBookCommand implements CommandExecutor, TabCompleter {
    private final ItemBookManager bm;
    private final ItemBookSettingsManager sm;

    private static final List<String> SUB_COMMANDS = List.of("목록", "만들기", "지우기", "도감설정", "열기", "책", "테두리설정", "초기화", "전체지급");
    // 탭 눌렀을 때 기존 도감 이름 목록을 보여줄 서브커맨드
    private static final List<String> BOOK_ARG_SUBS = List.of("지우기", "도감설정", "열기", "책", "초기화", "전체지급");

    public ItemBookCommand(ItemBookManager bm, ItemBookSettingsManager sm) {
        this.bm = bm;
        this.sm = sm;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("§e/도감 목록");
            sender.sendMessage("§e/도감 만들기 [이름]");
            sender.sendMessage("§e/도감 지우기 [이름]");
            sender.sendMessage("§e/도감 도감설정 [이름]");
            sender.sendMessage("§e/도감 열기 [이름]");
            sender.sendMessage("§e/도감 책 [이름]");
            sender.sendMessage("§e/도감 테두리설정");
            sender.sendMessage("§e/도감 초기화 [이름] §7- 해당 도감의 모든 유저 진행도를 0%로 초기화합니다.");
            sender.sendMessage("§e/도감 전체지급 [이름] §7- 도감 등록에 필요한 모든 아이템을 인벤토리에 지급합니다.");
            return true;
        }

        String sub = args[0];

        // 1. 단일 인자 명령어 처리
        if (sub.equals("목록")) {
            sender.sendMessage("§a[ 도감 목록 ]");
            for (String b : bm.getBookList()) sender.sendMessage("§7- §f" + b);
            return true;
        }

        if (sub.equals("테두리설정")) {
            if (!sender.hasPermission("utilitycore.admin")) {
                sender.sendMessage("§c권한이 없습니다.");
                return true;
            }
            if (sender instanceof Player p) {
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) {
                    p.sendMessage("§c손에 테두리로 설정할 아이템을 들어주세요.");
                } else {
                    ItemStack frame = hand.clone();
                    frame.setAmount(1);
                    bm.setFrameItem(frame);
                    p.sendMessage("§a도감 GUI 전체의 테두리 아이템이 손에 든 아이템으로 변경되었습니다.");
                }
            } else {
                sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
            }
            return true;
        }

        // 2. 이름 누락 시 안내 메시지 출력
        if (args.length < 2) {
            sender.sendMessage("§c도감 이름을 입력해주세요! (예: /도감 " + sub + " 광물)");
            return true;
        }
        
        String book = args[1];
        boolean adminOnly = sub.equals("만들기") || sub.equals("지우기") || sub.equals("도감설정") || sub.equals("초기화") || sub.equals("전체지급");

        if (adminOnly && !sender.hasPermission("utilitycore.admin")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }

        // 방어 로직: 만들기/지우기를 제외하고, 도감이 존재하는지 미리 검사
        if (!sub.equals("만들기") && !bm.getBookList().contains(book)) {
            sender.sendMessage("§c[" + book + "] 도감이 존재하지 않습니다.");
            sender.sendMessage("§7먼저 '/도감 만들기 " + book + "' 명령어로 도감을 생성해주세요.");
            return true;
        }

        switch (sub) {
            case "만들기" -> {
                if (bm.createBook(book)) sender.sendMessage("§a" + book + " 도감 생성 완료.");
                else sender.sendMessage("§c이미 존재합니다.");
            }
            case "지우기" -> {
                if (bm.deleteBook(book)) sender.sendMessage("§c" + book + " 도감 삭제 완료.");
            }
            case "초기화" -> {
                if (bm.resetBookProgress(book)) sender.sendMessage("§a[" + book + "] 도감의 모든 유저 진행도가 초기화되었습니다.");
            }
            case "전체지급" -> {
                if (sender instanceof Player p) bm.giveAllRequiredItems(p, book);
            }
            case "도감설정" -> {
                if (sender instanceof Player p) sm.openMainHub(p, book);
            }
            case "열기" -> {
                if (sender instanceof Player p) p.openInventory(bm.createUserGUI(p, book, 1));
            }
            case "책" -> {
                if (sender instanceof Player p) {
                    ItemGiver.give(p, bm.createBookItem(book), "도감");
                    p.sendMessage("§a" + book + "도감 책을 지급했습니다.");
                }
            }
            default -> sender.sendMessage("§c알 수 없는 명령어입니다.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return partialMatch(SUB_COMMANDS, args[0]);
        }
        if (args.length == 2 && BOOK_ARG_SUBS.contains(args[0])) {
            return partialMatch(bm.getBookList(), args[1]);
        }
        return Collections.emptyList();
    }

    private List<String> partialMatch(List<String> options, String input) {
        List<String> result = new ArrayList<>();
        StringUtil.copyPartialMatches(input, options, result);
        Collections.sort(result);
        return result;
    }
}