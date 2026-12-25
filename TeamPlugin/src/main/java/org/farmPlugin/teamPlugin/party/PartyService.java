package org.farmPlugin.teamPlugin.party;

import org.farmPlugin.teamPlugin.api.FinderTarget;
import org.farmPlugin.teamPlugin.api.MemberState;
import org.farmPlugin.teamPlugin.api.PartyChangeEvent.Reason;
import org.farmPlugin.teamPlugin.api.PartyView;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;

/** 파티 규칙. 서버 기능을 쓰지 않고, 바뀐 일은 PartyListener로 알린다. 메인 스레드에서만 부른다. */
public final class PartyService {

    private record Pending(String name, long expiresAt) {
    }

    private record Recruit(String targetId, int wanted, String note) {
    }

    private PartySettings settings;
    private final LongSupplier clock;
    private final PartyListener listener;

    private final Map<UUID, Party> parties = new LinkedHashMap<>();
    private final Map<UUID, Party> byPlayer = new HashMap<>();
    /** 받는 사람 -> 파티 id -> 초대한 파티장 */
    private final Map<UUID, Map<UUID, Pending>> invites = new HashMap<>();
    /** 파티 id -> 신청한 사람 */
    private final Map<UUID, Map<UUID, Pending>> requests = new HashMap<>();
    private final Map<UUID, Recruit> recruits = new LinkedHashMap<>();
    /** 설정 파일에 적힌 모집 목적. */
    private List<FinderTarget> configuredTargets = List.of();
    /** 다른 모듈이 더한 모집 목적. 설정을 다시 읽어도 남는다. */
    private final Map<String, FinderTarget> addedTargets = new LinkedHashMap<>();
    private boolean dirty;

    public PartyService(PartySettings settings, LongSupplier clock, PartyListener listener) {
        this.settings = settings;
        this.clock = clock;
        this.listener = listener;
    }

    // ---- 조회 ----

    public PartySettings settings() {
        return settings;
    }

    public Optional<PartyView> partyOf(UUID player) {
        return Optional.ofNullable(byPlayer.get(player)).map(Party::view);
    }

    public Optional<PartyView> partyById(UUID partyId) {
        return Optional.ofNullable(parties.get(partyId)).map(Party::view);
    }

    public List<PartyView> allParties() {
        return parties.values().stream().map(Party::view).toList();
    }

    public boolean areTogether(UUID first, UUID second) {
        Party party = byPlayer.get(first);
        return first.equals(second) || party != null && party == byPlayer.get(second);
    }

    /** 파티원의 마지막 이름. 파티가 없으면 "?". */
    public String nameOf(UUID player) {
        Party party = byPlayer.get(player);
        return party == null ? "?" : party.members.get(player).name;
    }

    public MemberState stateOf(UUID player) {
        Party party = byPlayer.get(player);
        return party == null ? MemberState.NORMAL : party.members.get(player).state;
    }

    public void setState(UUID player, MemberState state) {
        Party party = byPlayer.get(player);
        if (party != null) party.members.get(player).state = state;
    }

    // ---- 만들기와 나가기 ----

    public void create(UUID player, String name) throws PartyException {
        if (byPlayer.containsKey(player)) throw new PartyException("이미 파티에 있습니다.");
        newParty(player, name);
    }

    public void leave(UUID player) throws PartyException {
        remove(requireParty(player), player, Reason.LEFT);
    }

    public void kick(UUID leader, String targetName) throws PartyException {
        Party party = requireUnlocked(requireLeader(leader));
        UUID target = requireMember(party, targetName);
        if (target.equals(leader)) throw new PartyException("자기 자신은 추방할 수 없습니다.");
        remove(party, target, Reason.KICKED);
    }

    public void transfer(UUID leader, String targetName) throws PartyException {
        Party party = requireLeader(leader);
        UUID target = requireMember(party, targetName);
        if (target.equals(leader)) throw new PartyException("이미 파티장입니다.");
        if (!party.members.get(target).online()) throw new PartyException("접속 중인 파티원에게만 넘길 수 있습니다.");
        setLeader(party, target);
    }

    public void disband(UUID leader) throws PartyException {
        disband(requireUnlocked(requireLeader(leader)));
    }

    // ---- 초대와 신청 ----

    /** 파티가 없으면 만든다. */
    public void invite(UUID leader, String leaderName, UUID target, String targetName) throws PartyException {
        if (leader.equals(target)) throw new PartyException("자기 자신은 초대할 수 없습니다.");
        Party party = byPlayer.get(leader);
        if (party != null) {
            requireRoom(requireUnlocked(requireLeader(leader)));
            if (party == byPlayer.get(target)) throw new PartyException(targetName + "님은 이미 우리 파티에 있습니다.");
        }
        if (!canMove(target)) throw new PartyException(targetName + "님은 이미 다른 파티에 있습니다.");
        if (party != null && pending(invites, target, party.id) != null) {
            throw new PartyException(targetName + "님이 아직 앞의 초대에 답하지 않았습니다.");
        }
        if (party == null) party = newParty(leader, leaderName);
        put(invites, target, party.id, leaderName);
    }

    /** 모집 중인 파티에 신청한다. 파티장의 UUID를 돌려준다. */
    public UUID apply(UUID player, String name, String leaderName) throws PartyException {
        Party party = null;
        for (UUID id : recruits.keySet()) {
            Party candidate = parties.get(id);
            if (candidate.members.get(candidate.leader).name.equalsIgnoreCase(leaderName)) party = candidate;
        }
        if (party == null) throw new PartyException("모집 중인 파티를 찾을 수 없습니다.");
        if (party == byPlayer.get(player)) throw new PartyException("우리 파티에는 신청할 수 없습니다.");
        requireRoom(requireUnlocked(party));
        if (!canMove(player)) throw new PartyException("먼저 지금 파티에서 나가야 합니다.");
        if (!party.members.get(party.leader).online()) throw new PartyException("파티장이 접속 중이 아닙니다.");
        if (pending(requests, party.id, player) != null) throw new PartyException("이미 신청했습니다. 파티장의 답을 기다려 주세요.");
        put(requests, party.id, player, name);
        return party.leader;
    }

    /** 이름이 같은 신청이 있으면 신청을, 없으면 초대를 수락한다. */
    public void accept(UUID player, String name, String otherName) throws PartyException {
        Party own = byPlayer.get(player);
        UUID applicant = own != null && own.leader.equals(player) ? findPending(requests, own.id, otherName) : null;
        if (applicant != null) {
            requireRoom(requireUnlocked(own));
            Pending request = removePending(requests, own.id, applicant);
            if (!canMove(applicant)) throw new PartyException(request.name + "님은 이미 다른 파티에 있습니다.");
            join(own, applicant, request.name);
            return;
        }
        UUID partyId = findPending(invites, player, otherName);
        Party party = partyId == null ? null : parties.get(partyId);
        if (party == null) throw new PartyException("받은 초대나 신청이 없거나 시간이 지났습니다.");
        if (!canMove(player)) throw new PartyException("먼저 지금 파티에서 나가야 합니다.");
        requireRoom(requireUnlocked(party));
        join(party, player, name);
    }

    /** 거절당한 사람의 UUID를 돌려준다. */
    public UUID deny(UUID player, String otherName) throws PartyException {
        Party own = byPlayer.get(player);
        UUID applicant = own != null && own.leader.equals(player) ? findPending(requests, own.id, otherName) : null;
        if (applicant != null) {
            removePending(requests, own.id, applicant);
            return applicant;
        }
        UUID partyId = findPending(invites, player, otherName);
        Party party = partyId == null ? null : parties.get(partyId);
        if (party == null) throw new PartyException("받은 초대나 신청이 없거나 시간이 지났습니다.");
        removePending(invites, player, partyId);
        return party.leader;
    }

    /** 바뀐 설정을 적용한다. 지금 파티는 그대로 두고, 더는 맞지 않는 모집만 내린다. */
    public void configure(PartySettings next, List<FinderTarget> targets) {
        settings = next;
        configuredTargets = List.copyOf(targets);
        recruits.values().removeIf(recruit -> target(recruit.targetId) == null || recruit.wanted > settings.maxSize());
    }

    // ---- 파티 찾기 ----

    public void addTarget(FinderTarget target) {
        addedTargets.put(target.id(), target);
    }

    public Collection<FinderTarget> targets() {
        Map<String, FinderTarget> result = new LinkedHashMap<>();
        configuredTargets.forEach(target -> result.put(target.id(), target));
        result.putAll(addedTargets);
        return List.copyOf(result.values());
    }

    private FinderTarget target(String id) {
        return targets().stream().filter(target -> target.id().equals(id)).findFirst().orElse(null);
    }

    /** 파티가 없으면 만든다. 이미 올린 모집이 있으면 바꾼다. */
    public void recruit(UUID leader, String leaderName, String targetName, int wanted, String note) throws PartyException {
        FinderTarget target = targets().stream()
                .filter(each -> each.commandName().equalsIgnoreCase(targetName) || each.id().equalsIgnoreCase(targetName))
                .findFirst().orElseThrow(() -> new PartyException("없는 모집 목적입니다: " + targetName));
        if (wanted < target.minSize() || wanted > settings.maxSize()) {
            throw new PartyException(target.name() + "의 인원은 " + target.minSize() + "명부터 " + settings.maxSize() + "명까지 고를 수 있습니다.");
        }
        if (note.length() > settings.noteLength()) throw new PartyException("한마디는 " + settings.noteLength() + "자까지 쓸 수 있습니다.");
        Party party = byPlayer.get(leader);
        if (party != null) {
            requireUnlocked(requireLeader(leader));
            if (party.members.size() >= wanted) throw new PartyException("지금 파티원이 이미 " + party.members.size() + "명입니다.");
        } else {
            party = newParty(leader, leaderName);
        }
        recruits.put(party.id, new Recruit(target.id(), wanted, note));
    }

    public void cancelRecruit(UUID leader) throws PartyException {
        if (recruits.remove(requireLeader(leader).id) == null) throw new PartyException("올려 둔 모집이 없습니다.");
    }

    public boolean isRecruiting(UUID player) {
        Party party = byPlayer.get(player);
        return party != null && recruits.containsKey(party.id);
    }

    /** 지금 신청할 수 있는 모집만. 잠겼거나 파티장이 접속 중이 아니면 뺀다. */
    public List<Listing> listings() {
        List<Listing> result = new ArrayList<>();
        recruits.forEach((id, recruit) -> {
            Party party = parties.get(id);
            Party.Member leader = party.members.get(party.leader);
            if (party.lockReason != null || !leader.online()) return;
            result.add(new Listing(target(recruit.targetId), recruit.wanted, recruit.note, leader.name,
                    party.members.values().stream().map(member -> member.name).toList()));
        });
        return result;
    }

    // ---- 다른 모듈과 관리자 ----

    public void lock(UUID partyId, String reason) {
        Party party = parties.get(partyId);
        if (party != null) party.lockReason = reason;
    }

    public void unlock(UUID partyId) {
        Party party = parties.get(partyId);
        if (party != null) party.lockReason = null;
    }

    public void forceDisband(UUID member) throws PartyException {
        Party party = byPlayer.get(member);
        if (party == null) throw new PartyException("그 유저는 파티가 없습니다.");
        disband(party);
    }

    /** 잠금은 무시하지만 최대 인원은 지킨다. 다른 파티에 있으면 거기서 뺀다. */
    public void forceJoin(UUID player, String name, UUID member) throws PartyException {
        Party party = byPlayer.get(member);
        if (party == null) throw new PartyException("그 파티원은 파티가 없습니다.");
        Party current = byPlayer.get(player);
        if (current == party) throw new PartyException("이미 같은 파티에 있습니다.");
        requireRoom(party);
        if (current != null) remove(current, player, Reason.LEFT);
        join(party, player, name);
    }

    // ---- 접속과 시간 ----

    /** 접속했다. 이름이 바뀌었으면 고친다. 파티가 있으면 true. */
    public boolean connected(UUID player, String name) {
        Party party = byPlayer.get(player);
        if (party == null) return false;
        Party.Member member = party.members.get(player);
        member.setOnline();
        if (!member.name.equals(name)) {
            member.name = name;
            dirty = true;
        }
        return true;
    }

    /** 접속이 끊겼다. 파티가 있으면 자리를 남기고 true. */
    public boolean disconnected(UUID player) {
        invites.remove(player);
        requests.values().forEach(map -> map.remove(player));
        Party party = byPlayer.get(player);
        if (party == null) return false;
        party.members.get(player).setOffline(clock.getAsLong());
        return true;
    }

    /** 1초마다 부른다. 지난 초대와 신청을 지우고, 자리 만료와 파티장 넘기기를 처리한다. */
    public void tick() {
        long now = clock.getAsLong();
        for (Map<UUID, Map<UUID, Pending>> all : List.of(invites, requests)) {
            all.values().forEach(map -> map.values().removeIf(pending -> pending.expiresAt <= now));
            all.values().removeIf(Map::isEmpty);
        }
        for (Party party : List.copyOf(parties.values())) {
            for (UUID uuid : List.copyOf(party.members.keySet())) {
                Party.Member member = party.members.get(uuid);
                if (member != null && member.offlineFor(now, settings.seatMillis())) remove(party, uuid, Reason.EXPIRED);
            }
            Party.Member leader = party.members.get(party.leader);
            UUID next = party.firstOnline();
            if (leader != null && next != null && leader.offlineFor(now, settings.leaderTransferMillis())) setLeader(party, next);
        }
    }

    // ---- 저장 ----

    /** 저장할 것이 있었는지 돌려주고 표시를 지운다. */
    public boolean takeDirty() {
        boolean result = dirty;
        dirty = false;
        return result;
    }

    public List<SavedParty> snapshot() {
        return parties.values().stream().map(party -> {
            Map<UUID, String> members = new LinkedHashMap<>();
            party.members.forEach((uuid, member) -> members.put(uuid, member.name));
            return new SavedParty(party.id, party.leader, members);
        }).toList();
    }

    /** 켤 때 한 번 부른다. 모두 지금 접속이 끊긴 것으로 본다. */
    public void restore(List<SavedParty> saved) {
        long now = clock.getAsLong();
        for (SavedParty each : saved) {
            Party party = new Party(each.id(), each.leader());
            each.members().forEach((uuid, name) -> {
                if (byPlayer.putIfAbsent(uuid, party) != null) return; // 파일을 손으로 고쳐 두 파티에 들어 있는 경우
                Party.Member member = new Party.Member(name);
                member.setOffline(now);
                party.members.put(uuid, member);
            });
            if (party.members.isEmpty()) continue;
            if (!party.members.containsKey(party.leader)) party.leader = party.members.keySet().iterator().next();
            parties.put(party.id, party);
        }
    }

    // ---- 안쪽 ----

    private Party newParty(UUID leader, String name) {
        Party party = new Party(UUID.randomUUID(), leader);
        party.members.put(leader, new Party.Member(name));
        parties.put(party.id, party);
        byPlayer.put(leader, party);
        forget(leader);
        dirty = true;
        listener.changed(party.view(), Reason.CREATED, leader, name);
        return party;
    }

    private void join(Party party, UUID player, String name) {
        Party solo = byPlayer.get(player);
        if (solo != null) remove(solo, player, Reason.LEFT);
        party.members.put(player, new Party.Member(name));
        byPlayer.put(player, party);
        forget(player);
        dirty = true;
        listener.changed(party.view(), Reason.JOINED, player, name);
        Recruit recruit = recruits.get(party.id);
        if (recruit != null && party.members.size() >= recruit.wanted) {
            recruits.remove(party.id);
            listener.listingFilled(party.view());
        }
    }

    private void remove(Party party, UUID player, Reason reason) {
        String name = party.members.remove(player).name;
        byPlayer.remove(player);
        dirty = true;
        boolean leaderLeft = party.leader.equals(player);
        if (party.members.isEmpty()) {
            drop(party);
        } else if (leaderLeft) {
            UUID next = party.firstOnline();
            party.leader = next != null ? next : party.members.keySet().iterator().next();
        }
        listener.changed(party.view(), reason, player, name);
        if (party.members.isEmpty()) {
            listener.changed(party.view(), Reason.DISBANDED, player, name);
        } else if (leaderLeft) {
            listener.changed(party.view(), Reason.LEADER_CHANGED, party.leader, party.members.get(party.leader).name);
        }
    }

    private void disband(Party party) {
        PartyView last = party.view();
        String leaderName = party.members.get(party.leader).name;
        party.members.keySet().forEach(byPlayer::remove);
        drop(party);
        dirty = true;
        listener.changed(last, Reason.DISBANDED, last.leader(), leaderName);
    }

    private void drop(Party party) {
        parties.remove(party.id);
        requests.remove(party.id);
        recruits.remove(party.id);
        invites.values().forEach(map -> map.remove(party.id));
    }

    private void setLeader(Party party, UUID next) {
        party.leader = next;
        dirty = true;
        listener.changed(party.view(), Reason.LEADER_CHANGED, next, party.members.get(next).name);
    }

    /** 파티가 정해졌으니 받은 초대와 보낸 신청을 지운다. */
    private void forget(UUID player) {
        invites.remove(player);
        requests.values().forEach(map -> map.remove(player));
    }

    /** 파티가 없거나, 혼자인 파티라 바로 옮길 수 있는지. */
    private boolean canMove(UUID player) {
        Party party = byPlayer.get(player);
        return party == null || party.members.size() == 1 && party.lockReason == null;
    }

    private Party requireParty(UUID player) throws PartyException {
        Party party = byPlayer.get(player);
        if (party == null) throw new PartyException("파티가 없습니다.");
        return party;
    }

    private Party requireLeader(UUID player) throws PartyException {
        Party party = requireParty(player);
        if (!party.leader.equals(player)) throw new PartyException("파티장만 할 수 있습니다.");
        return party;
    }

    private Party requireUnlocked(Party party) throws PartyException {
        if (party.lockReason != null) throw new PartyException("지금은 할 수 없습니다: " + party.lockReason);
        return party;
    }

    private void requireRoom(Party party) throws PartyException {
        if (party.members.size() >= settings.maxSize()) throw new PartyException("파티가 가득 찼습니다. (최대 " + settings.maxSize() + "명)");
    }

    private static UUID requireMember(Party party, String name) throws PartyException {
        for (Map.Entry<UUID, Party.Member> entry : party.members.entrySet()) {
            if (entry.getValue().name.equalsIgnoreCase(name)) return entry.getKey();
        }
        throw new PartyException("우리 파티에 없는 유저입니다: " + name);
    }

    private void put(Map<UUID, Map<UUID, Pending>> all, UUID owner, UUID key, String name) {
        all.computeIfAbsent(owner, ignored -> new LinkedHashMap<>())
                .put(key, new Pending(name, clock.getAsLong() + settings.requestMillis()));
    }

    private Pending pending(Map<UUID, Map<UUID, Pending>> all, UUID owner, UUID key) {
        Pending pending = all.getOrDefault(owner, Map.of()).get(key);
        return pending != null && pending.expiresAt > clock.getAsLong() ? pending : null;
    }

    private UUID findPending(Map<UUID, Map<UUID, Pending>> all, UUID owner, String name) {
        for (Map.Entry<UUID, Pending> entry : all.getOrDefault(owner, Map.of()).entrySet()) {
            if (entry.getValue().name.equalsIgnoreCase(name) && entry.getValue().expiresAt > clock.getAsLong()) return entry.getKey();
        }
        return null;
    }

    private static Pending removePending(Map<UUID, Map<UUID, Pending>> all, UUID owner, UUID key) {
        return all.get(owner).remove(key);
    }
}
