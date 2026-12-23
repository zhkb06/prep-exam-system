package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.prep_exam_system_backend.cache.CacheService;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.common.ScoreUtil;
import com.example.prep_exam_system_backend.dto.PracticeDtos.QuestionVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.CreatePlanRequest;
import com.example.prep_exam_system_backend.dto.SmartDtos.KnowledgeStatVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.LeaderboardEntryVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.LeaderboardVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.OverviewVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.PlanTaskVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.PlanVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.RecommendationVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.ReportVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.SubjectStatVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.TrendPointVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.WeakPointVO;
import com.example.prep_exam_system_backend.entity.Chapter;
import com.example.prep_exam_system_backend.entity.ExamRecord;
import com.example.prep_exam_system_backend.entity.Favorite;
import com.example.prep_exam_system_backend.entity.KnowledgeMastery;
import com.example.prep_exam_system_backend.entity.KnowledgePoint;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.entity.StudyPlan;
import com.example.prep_exam_system_backend.entity.StudyRecord;
import com.example.prep_exam_system_backend.entity.Subject;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.entity.WrongQuestion;
import com.example.prep_exam_system_backend.mapper.ExamRecordMapper;
import com.example.prep_exam_system_backend.mapper.FavoriteMapper;
import com.example.prep_exam_system_backend.mapper.KnowledgeMasteryMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import com.example.prep_exam_system_backend.mapper.StudyPlanMapper;
import com.example.prep_exam_system_backend.mapper.StudyRecordMapper;
import com.example.prep_exam_system_backend.mapper.SubjectMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import com.example.prep_exam_system_backend.mapper.WrongQuestionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 智能备考核心服务：
 * 学情报告、薄弱知识点诊断、智能组题、每日学习计划、Redis 排行榜。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmartService {

    private static final String CACHE_REPORT = "report:";
    private static final int STREAK_LOOKBACK_DAYS = 365;

    private final StudyRecordMapper studyRecordMapper;
    private final WrongQuestionMapper wrongQuestionMapper;
    private final KnowledgeMasteryMapper knowledgeMasteryMapper;
    private final FavoriteMapper favoriteMapper;
    private final ExamRecordMapper examRecordMapper;
    private final StudyPlanMapper studyPlanMapper;
    private final QuestionMapper questionMapper;
    private final SubjectMapper subjectMapper;
    private final UserMapper userMapper;
    private final MetaService metaService;
    private final QuestionSupport questionSupport;
    private final CacheService cacheService;
    private final JsonMapper jsonMapper;
    private final CategoryService categoryService;

    // ------------------------------------------------------------------ 排行榜（Redis ZSet）

    private String rankKey() {
        LocalDate today = LocalDate.now();
        int year = today.get(IsoFields.WEEK_BASED_YEAR);
        int week = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        return "rank:week:" + year + "-W" + week;
    }

    public void addPoints(Long userId, boolean correct) {
        cacheService.zIncr(rankKey(), String.valueOf(userId), correct ? 2.0 : 1.0, Duration.ofDays(8));
    }

    public void evictUserCache(Long userId) {
        cacheService.delete(CACHE_REPORT + userId);
    }

    public LeaderboardVO leaderboard(Long userId) {
        String key = rankKey();
        List<CacheService.ScoreMember> top = cacheService.zTop(key, 10);
        List<Long> ids = top.stream().map(m -> {
            try {
                return Long.valueOf(m.member());
            } catch (NumberFormatException e) {
                return null;
            }
        }).filter(java.util.Objects::nonNull).toList();
        Map<Long, User> users = ids.isEmpty() ? Map.of() : userMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        List<LeaderboardEntryVO> list = new ArrayList<>();
        int rank = 1;
        for (CacheService.ScoreMember m : top) {
            Long uid = null;
            try {
                uid = Long.valueOf(m.member());
            } catch (NumberFormatException ignored) {
            }
            User u = uid == null ? null : users.get(uid);
            String nickname = u == null ? "备考同学" : (u.getNickname() == null || u.getNickname().isBlank() ? u.getUsername() : u.getNickname());
            list.add(new LeaderboardEntryVO(rank++, uid, nickname, Math.round(m.score()), m.member().equals(String.valueOf(userId))));
        }
        Long rankIdx = cacheService.zRevRank(key, String.valueOf(userId));
        Double myScore = cacheService.zScore(key, String.valueOf(userId));
        return new LeaderboardVO("本周学习积分榜（答对 +2，答错 +1）", list,
                rankIdx == null ? null : rankIdx.intValue() + 1,
                myScore == null ? 0L : Math.round(myScore));
    }

    // ------------------------------------------------------------------ 学情报告

    public ReportVO report(Long userId) {
        String key = CACHE_REPORT + userId;
        String cached = cacheService.get(key);
        if (cached != null) {
            try {
                return jsonMapper.readValue(cached, new TypeReference<ReportVO>() {
                });
            } catch (Exception e) {
                log.warn("学情报告缓存解析失败: {}", e.getMessage());
            }
        }
        ReportVO report = buildReport(userId);
        try {
            cacheService.set(key, jsonMapper.writeValueAsString(report), Duration.ofSeconds(30));
        } catch (Exception e) {
            log.warn("写入学情报告缓存失败: {}", e.getMessage());
        }
        return report;
    }

    public OverviewVO overview(Long userId) {
        return report(userId).overview();
    }

    private ReportVO buildReport(Long userId) {
        User user = userMapper.selectById(userId);
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();

        List<StudyRecord> records = studyRecordMapper.selectList(new LambdaQueryWrapper<StudyRecord>()
                .eq(StudyRecord::getUserId, userId).orderByAsc(StudyRecord::getCreateTime));
        List<KnowledgeMastery> masteryList = knowledgeMasteryMapper.selectList(new LambdaQueryWrapper<KnowledgeMastery>()
                .eq(KnowledgeMastery::getUserId, userId));

        int totalAnswered = records.size();
        int totalCorrect = (int) records.stream().filter(r -> r.getIsCorrect() != null && r.getIsCorrect() == 1).count();
        List<StudyRecord> todayRecords = records.stream().filter(r -> r.getCreateTime() != null && !r.getCreateTime().isBefore(todayStart)).toList();
        int todayAnswered = todayRecords.size();
        int todayCorrect = (int) todayRecords.stream().filter(r -> r.getIsCorrect() != null && r.getIsCorrect() == 1).count();

        Set<LocalDate> studyDates = records.stream().filter(r -> r.getCreateTime() != null)
                .map(r -> r.getCreateTime().toLocalDate()).collect(Collectors.toSet());
        int studyDays = studyDates.size();
        int consecutiveDays = 0;
        LocalDate cursor = studyDates.contains(today) ? today : today.minusDays(1);
        while (studyDates.contains(cursor)) {
            consecutiveDays++;
            cursor = cursor.minusDays(1);
        }

        int wrongPending = countPendingWrong(userId);
        int favoriteCount = countFavorite(userId);
        List<ExamRecord> exams = examRecordMapper.selectList(new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getUserId, userId).eq(ExamRecord::getStatus, 1));
        BigDecimal avgExamScore = exams.isEmpty() ? BigDecimal.ZERO
                : ScoreUtil.round1(exams.stream().map(e -> e.getScore() == null ? 0.0 : e.getScore().doubleValue())
                .mapToDouble(Double::doubleValue).average().orElse(0));
        LocalDate examDate = user == null ? null : user.getExamDate();
        long daysLeft = examDate == null ? 0 : Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(today, examDate));
        int dailyGoal = user == null || user.getDailyGoal() == null ? 20 : user.getDailyGoal();

        OverviewVO overview = new OverviewVO(totalAnswered, totalCorrect, pct(totalCorrect, totalAnswered),
                todayAnswered, todayCorrect, studyDays, consecutiveDays, wrongPending, favoriteCount, exams.size(),
                avgExamScore, daysLeft, examDate, dailyGoal, todayAnswered);

        // 科目统计（学生只统计本报考大类科目）
        Set<Long> allowedSubjects = categoryService.allowedSubjectIds(user);
        Map<Long, Subject> subjectMap = metaService.subjectMap();
        Map<Long, Long> questionCountBySubject = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                        .eq(Question::getStatus, 1).select(Question::getId, Question::getSubjectId)).stream()
                .collect(Collectors.groupingBy(Question::getSubjectId, Collectors.counting()));
        List<SubjectStatVO> subjectStats = new ArrayList<>();
        List<Subject> orderedSubjects = subjectMapper.selectList(new LambdaQueryWrapper<Subject>()
                .orderByAsc(Subject::getSortNo).orderByAsc(Subject::getId)).stream()
                .filter(s -> allowedSubjects.isEmpty() || allowedSubjects.contains(s.getId()))
                .toList();
        for (Subject s : orderedSubjects) {
            List<StudyRecord> subRecords = records.stream().filter(r -> s.getId().equals(r.getSubjectId())).toList();
            int answered = (int) subRecords.stream().map(StudyRecord::getQuestionId).distinct().count();
            int correct = (int) subRecords.stream().filter(r -> r.getIsCorrect() != null && r.getIsCorrect() == 1).count();
            int totalQ = questionCountBySubject.getOrDefault(s.getId(), 0L).intValue();
            subjectStats.add(new SubjectStatVO(s.getId(), s.getName(), s.getColor() == null ? "#6366f1" : s.getColor(),
                    totalQ, answered, correct, pct(correct, subRecords.size()), pct(answered, totalQ)));
        }

        // 知识点统计：覆盖本大类题库全部知识点（未练习的也会返回，掌握度 0、作答次数 0），保证 3D 沙盘与题库知识点一一对应
        List<KnowledgeStatVO> knowledgeStats = buildKnowledgeStats(userId, allowedSubjects);
        knowledgeStats.sort(Comparator.comparing(KnowledgeStatVO::masteryScore)
                .thenComparing(Comparator.comparingInt(KnowledgeStatVO::questionCount).reversed()));

        List<WeakPointVO> weakPoints = toWeakPoints(knowledgeStats, 5);

        // 最近 7 天趋势
        List<TrendPointVO> trend = new ArrayList<>();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM-dd");
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            List<StudyRecord> dayRecords = records.stream().filter(r -> r.getCreateTime() != null && r.getCreateTime().toLocalDate().equals(d)).toList();
            int c = (int) dayRecords.stream().filter(r -> r.getIsCorrect() != null && r.getIsCorrect() == 1).count();
            trend.add(new TrendPointVO(d.format(fmt), dayRecords.size(), c, pct(c, dayRecords.size())));
        }

        // 学习建议
        List<String> suggestions = new ArrayList<>();
        if (totalAnswered == 0) {
            suggestions.add("还没有答题记录，建议先完成一组章节练习，系统将自动生成薄弱知识点画像。");
        }
        if (examDate != null) {
            if (daysLeft == 0) {
                suggestions.add("今天就是考试日，保持平稳心态，考前快速浏览错题本即可。");
            } else if (daysLeft <= 30) {
                suggestions.add("距离考试还有 " + daysLeft + " 天，建议每周完成 2~3 套限时模拟考试，训练答题节奏。");
            } else {
                suggestions.add("距离考试还有 " + daysLeft + " 天，现阶段以打基础为主，按章节系统刷题并及时复盘。");
            }
        } else {
            suggestions.add("尚未设置考试日期，建议在个人中心填写，便于系统为你规划倒计时与学习节奏。");
        }
        if (wrongPending > 0) {
            suggestions.add("当前有 " + wrongPending + " 道错题待复习，建议优先完成错题复盘。");
        }
        if (!weakPoints.isEmpty()) {
            WeakPointVO first = weakPoints.get(0);
            suggestions.add("薄弱知识点「" + first.kpName() + "」正确率仅 " + first.accuracy() + "%，建议使用智能推荐进行专项突破。");
        }
        if (consecutiveDays >= 3) {
            suggestions.add("已连续学习 " + consecutiveDays + " 天，保持这个节奏，稳步提分。");
        }
        if (suggestions.size() == 1 && totalAnswered > 0) {
            suggestions.add("整体掌握情况良好，可以适当增加模拟考试频率，查漏补缺。");
        }

        return new ReportVO(overview, subjectStats, knowledgeStats, trend, weakPoints, suggestions);
    }

    private List<WeakPointVO> toWeakPoints(List<KnowledgeStatVO> stats, int limit) {
        return stats.stream()
                .filter(k -> k.totalCount() > 0 && k.accuracy().doubleValue() < 75)
                .sorted(Comparator.comparing((KnowledgeStatVO k) -> k.masteryScore())
                        .thenComparing(Comparator.comparingInt(KnowledgeStatVO::totalCount).reversed()))
                .limit(limit)
                .map(k -> new WeakPointVO(k.kpId(), k.kpName(), k.subjectId(), k.subjectName(), k.totalCount(),
                        k.accuracy(), k.masteryScore(),
                        "正确率 " + k.accuracy() + "%，建议回顾「" + k.kpName() + "」并完成专项练习"))
                .toList();
    }

    private List<KnowledgeStatVO> knowledgeStats(Long userId) {
        return buildKnowledgeStats(userId, categoryService.allowedSubjectIds(userId));
    }

    /**
     * 构建当前用户知识点的统计：以题库知识点为全集（学生仅限本报考大类科目），左连接知识掌握记录。
     * 未练习的知识点 totalCount/correctCount=0、masteryScore=0，questionCount 为该知识点在架题目数。
     */
    private List<KnowledgeStatVO> buildKnowledgeStats(Long userId, Set<Long> allowedSubjects) {
        Map<Long, KnowledgePoint> kpMap = metaService.knowledgePointMap();
        Map<Long, Chapter> chapterMap = metaService.chapterMap();
        Map<Long, Subject> subjectMap = metaService.subjectMap();
        Map<Long, Long> questionCountByKp = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                        .eq(Question::getStatus, 1).select(Question::getId, Question::getKpId)).stream()
                .filter(q -> q.getKpId() != null)
                .collect(Collectors.groupingBy(Question::getKpId, Collectors.counting()));
        Map<Long, KnowledgeMastery> masteryByKp = new HashMap<>();
        for (KnowledgeMastery m : knowledgeMasteryMapper.selectList(new LambdaQueryWrapper<KnowledgeMastery>()
                .eq(KnowledgeMastery::getUserId, userId))) {
            if (m.getKpId() != null) {
                masteryByKp.put(m.getKpId(), m);
            }
        }
        List<KnowledgeStatVO> list = new ArrayList<>();
        for (KnowledgePoint kp : kpMap.values()) {
            if (!allowedSubjects.isEmpty() && !allowedSubjects.contains(kp.getSubjectId())) {
                continue;
            }
            Chapter ch = chapterMap.get(kp.getChapterId());
            Subject s = subjectMap.get(kp.getSubjectId());
            KnowledgeMastery m = masteryByKp.get(kp.getId());
            int total = m == null || m.getTotalCount() == null ? 0 : m.getTotalCount();
            int correct = m == null || m.getCorrectCount() == null ? 0 : m.getCorrectCount();
            BigDecimal mastery = m == null || m.getMasteryScore() == null ? BigDecimal.ZERO : m.getMasteryScore();
            list.add(new KnowledgeStatVO(kp.getId(), kp.getName(), ch == null ? "" : ch.getName(),
                    kp.getSubjectId(), s == null ? "" : s.getName(), total, correct,
                    pct(correct, total), mastery,
                    questionCountByKp.getOrDefault(kp.getId(), 0L).intValue()));
        }
        return list;
    }

    // ------------------------------------------------------------------ 智能推荐

    public RecommendationVO recommendation(Long userId, Long subjectId, Integer count) {
        categoryService.checkSubjectAllowed(userId, subjectId);
        int limit = count == null || count < 1 ? 10 : Math.min(count, 30);
        List<KnowledgeStatVO> stats = knowledgeStats(userId).stream()
                .filter(k -> subjectId == null || subjectId.equals(k.subjectId())).toList();
        List<WeakPointVO> weakPoints = toWeakPoints(stats, 4);
        int dueReview = countDueReview(userId, subjectId);
        List<Question> questions = pickSmartQuestions(userId, subjectId, limit);
        List<QuestionVO> questionVOs = questionSupport.toVOs(questions, userId);

        String subjectName = null;
        if (subjectId != null) {
            Subject s = subjectMapper.selectById(subjectId);
            subjectName = s == null ? null : s.getName();
        }
        String title = (subjectName == null ? "全科" : subjectName) + " · 智能推荐练习";
        List<String> reasons = new ArrayList<>();
        if (dueReview > 0) {
            reasons.add("有 " + dueReview + " 道错题已到最佳复习时间，已优先安排");
        }
        if (!weakPoints.isEmpty()) {
            reasons.add("诊断出 " + weakPoints.size() + " 个薄弱知识点：" + weakPoints.stream().map(WeakPointVO::kpName).collect(Collectors.joining("、")));
        }
        if (stats.isEmpty()) {
            reasons.add("尚未形成完整学情画像，先通过摸底练习建立知识点掌握度");
        }
        if (reasons.isEmpty()) {
            reasons.add("当前掌握情况良好，为你随机抽取新题保持手感、拓展知识覆盖面");
        }
        String desc = "根据错题复习计划与知识点掌握度生成 " + questionVOs.size() + " 道个性化题目";
        return new RecommendationVO(title, desc, reasons, weakPoints, dueReview, questionVOs);
    }

    /** 智能组题：到期错题优先 -> 薄弱知识点专项 -> 其余新题补齐 */
    public List<Question> pickSmartQuestions(Long userId, Long subjectId, int count) {
        if (count <= 0) {
            return List.of();
        }
        categoryService.checkSubjectAllowed(userId, subjectId);
        Set<Long> allowed = categoryService.allowedSubjectIds(userId);
        List<Question> subjectQuestions = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                .eq(Question::getStatus, 1)
                .eq(subjectId != null, Question::getSubjectId, subjectId)
                .in(subjectId == null && !allowed.isEmpty(), Question::getSubjectId, allowed));
        if (subjectQuestions.isEmpty()) {
            return List.of();
        }
        Map<Long, Question> questionMap = subjectQuestions.stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        LinkedHashMap<Long, Question> selected = new LinkedHashMap<>();

        // 1. 到期错题优先
        List<WrongQuestion> wrongs = wrongQuestionMapper.selectList(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId).eq(WrongQuestion::getStatus, 0)
                .eq(subjectId != null, WrongQuestion::getSubjectId, subjectId)
                .in(subjectId == null && !allowed.isEmpty(), WrongQuestion::getSubjectId, allowed));
        wrongs.sort(Comparator.comparing(w -> w.getNextReviewTime() == null ? LocalDateTime.MIN : w.getNextReviewTime()));
        for (WrongQuestion w : wrongs) {
            if (selected.size() >= count) {
                break;
            }
            Question q = questionMap.get(w.getQuestionId());
            if (q != null) {
                selected.putIfAbsent(q.getId(), q);
            }
        }

        // 2. 薄弱知识点题目
        List<Long> weakKpIds = knowledgeStats(userId).stream()
                .filter(k -> subjectId == null || subjectId.equals(k.subjectId()))
                .filter(k -> k.accuracy().doubleValue() < 75)
                .sorted(Comparator.comparing(KnowledgeStatVO::masteryScore))
                .map(KnowledgeStatVO::kpId).toList();
        Set<Long> weakSet = new HashSet<>(weakKpIds);
        Set<Long> answeredIds = studyRecordMapper.selectList(new QueryWrapper<StudyRecord>()
                        .select("DISTINCT question_id").eq("user_id", userId)).stream()
                .map(StudyRecord::getQuestionId).filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());

        List<Question> weakPool = subjectQuestions.stream()
                .filter(q -> weakSet.contains(q.getKpId()) && !selected.containsKey(q.getId()))
                .collect(Collectors.toCollection(ArrayList::new));
        Collections.shuffle(weakPool);
        for (Question q : weakPool) {
            if (selected.size() >= count) {
                break;
            }
            selected.putIfAbsent(q.getId(), q);
        }

        // 3. 未做过的题目优先补齐，再随机补题
        List<Question> unseenPool = subjectQuestions.stream()
                .filter(q -> !selected.containsKey(q.getId()) && !answeredIds.contains(q.getId()))
                .collect(Collectors.toCollection(ArrayList::new));
        Collections.shuffle(unseenPool);
        for (Question q : unseenPool) {
            if (selected.size() >= count) {
                break;
            }
            selected.putIfAbsent(q.getId(), q);
        }
        List<Question> restPool = subjectQuestions.stream()
                .filter(q -> !selected.containsKey(q.getId()))
                .collect(Collectors.toCollection(ArrayList::new));
        Collections.shuffle(restPool);
        for (Question q : restPool) {
            if (selected.size() >= count) {
                break;
            }
            selected.putIfAbsent(q.getId(), q);
        }
        return new ArrayList<>(selected.values());
    }

    // ------------------------------------------------------------------ 每日学习计划

    public PlanVO todayPlan(Long userId) {
        User user = userMapper.selectById(userId);
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
        int dailyGoal = user == null || user.getDailyGoal() == null ? 20 : user.getDailyGoal();
        int pendingWrong = countPendingWrong(userId);

        if (dailyGoal < 1) {
            dailyGoal = 20;
        }
        List<StudyPlan> plans = ensureTodayPlans(user, userId, today, dailyGoal, pendingWrong);

        List<StudyRecord> todayRecords = studyRecordMapper.selectList(new LambdaQueryWrapper<StudyRecord>()
                .eq(StudyRecord::getUserId, userId)
                .ge(StudyRecord::getCreateTime, todayStart).lt(StudyRecord::getCreateTime, tomorrowStart));
        int practiceDone = (int) todayRecords.stream().filter(r -> !"exam".equals(r.getAnswerMode())).count();
        int reviewDone = (int) todayRecords.stream().filter(r -> "review".equals(r.getAnswerMode())).count();
        int smartDone = (int) todayRecords.stream().filter(r -> "smart".equals(r.getAnswerMode())).count();

        List<PlanTaskVO> tasks = new ArrayList<>();
        int completed = 0;
        LocalDateTime now = LocalDateTime.now();
        for (StudyPlan p : plans) {
            boolean customTask = "custom".equals(p.getTaskType());
            int done = switch (p.getTaskType()) {
                case "practice" -> practiceDone;
                case "review" -> reviewDone;
                case "smart" -> smartDone;
                default -> p.getDoneCount() == null ? 0 : p.getDoneCount();
            };
            int target = p.getTargetCount() == null ? 0 : p.getTargetCount();
            boolean finished = customTask
                    ? (p.getStatus() != null && p.getStatus() == 1)
                    : (target == 0 || done >= target);
            int clampedDone = customTask ? (finished ? 1 : 0) : Math.min(done, Math.max(target, done));
            if (finished) {
                completed++;
            }
            if (!java.util.Objects.equals(p.getDoneCount(), clampedDone) || !java.util.Objects.equals(p.getStatus(), finished ? 1 : 0)) {
                p.setDoneCount(clampedDone);
                p.setStatus(finished ? 1 : 0);
                p.setUpdateTime(now);
                studyPlanMapper.updateById(p);
            }
            String actionMode = switch (p.getTaskType()) {
                case "practice" -> "random";
                default -> p.getTaskType();
            };
            tasks.add(new PlanTaskVO(p.getId(), p.getTaskType(), p.getTitle(), p.getDescription(), target, clampedDone,
                    finished, actionMode, p.getSubjectId()));
        }

        LocalDate examDate = user == null ? null : user.getExamDate();
        long daysLeft = examDate == null ? 0 : Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(today, examDate));
        List<String> tips = new ArrayList<>();
        if (examDate != null && daysLeft > 0) {
            tips.add("距离考试还有 " + daysLeft + " 天，建议保持每日稳定的学习节奏。");
        } else if (examDate == null) {
            tips.add("设置考试日期后，系统会结合倒计时给出更精准的计划安排。");
        }
        if (pendingWrong > 5) {
            tips.add("待复习错题较多，建议优先完成错题复盘，再做新题。");
        }
        tips.add("建议顺序：每日刷题 → 智能攻坚 → 错题复盘，先巩固再拔高。");
        return new PlanVO(today, daysLeft, examDate, completed, tasks.size(), tasks, tips);
    }

    private StudyPlan newPlan(Long userId, LocalDate date, String type, String title, String desc, int target, int sort, LocalDateTime now) {
        StudyPlan p = new StudyPlan();
        p.setUserId(userId);
        p.setPlanDate(date);
        p.setTaskType(type);
        p.setTitle(title);
        p.setDescription(desc);
        p.setTargetCount(target);
        p.setDoneCount(0);
        p.setStatus(target == 0 ? 1 : 0);
        p.setSortNo(sort);
        p.setCreateTime(now);
        p.setUpdateTime(now);
        studyPlanMapper.insert(p);
        return p;
    }

    /** 确保当天默认的三条学习计划存在（刷题 / 错题复盘 / 智能攻坚），并返回当天全部计划 */
    private List<StudyPlan> ensureTodayPlans(User user, Long userId, LocalDate today, int dailyGoal, int pendingWrong) {
        List<StudyPlan> plans = studyPlanMapper.selectList(new LambdaQueryWrapper<StudyPlan>()
                .eq(StudyPlan::getUserId, userId).eq(StudyPlan::getPlanDate, today)
                .orderByAsc(StudyPlan::getSortNo));
        if (!plans.isEmpty()) {
            return plans;
        }
        LocalDateTime now = LocalDateTime.now();
        newPlan(userId, today, "practice", "每日刷题", "完成 " + dailyGoal + " 道练习题，巩固基础知识", dailyGoal, 1, now);
        newPlan(userId, today, "review", "错题复盘",
                pendingWrong > 0 ? "复习 " + Math.min(10, Math.max(3, pendingWrong)) + " 道待巩固错题，理清错误原因" : "暂无待复习错题，可回顾历史错题保持记忆",
                pendingWrong > 0 ? Math.min(10, Math.max(3, pendingWrong)) : 0, 2, now);
        newPlan(userId, today, "smart", "智能攻坚", "针对薄弱知识点完成 5 道智能推荐题", 5, 3, now);
        return studyPlanMapper.selectList(new LambdaQueryWrapper<StudyPlan>()
                .eq(StudyPlan::getUserId, userId).eq(StudyPlan::getPlanDate, today)
                .orderByAsc(StudyPlan::getSortNo));
    }

    /** 学生新建自定义学习计划（当天，排在默认任务之后），完成方式为手动打卡 */
    public PlanTaskVO createCustomPlan(Long userId, CreatePlanRequest req) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "用户不存在或登录已失效");
        }
        LocalDate today = LocalDate.now();
        int dailyGoal = user.getDailyGoal() == null ? 20 : user.getDailyGoal();
        List<StudyPlan> plans = ensureTodayPlans(user, userId, today, dailyGoal, countPendingWrong(userId));
        int maxSort = plans.stream().mapToInt(p -> p.getSortNo() == null ? 0 : p.getSortNo()).max().orElse(0);
        int target = req.targetCount() == null ? 0 : Math.max(0, Math.min(200, req.targetCount()));
        String title = req.title().trim();
        String desc = req.description() == null || req.description().isBlank()
                ? "自定义学习计划，完成后记得打卡"
                : req.description().trim();
        LocalDateTime now = LocalDateTime.now();
        StudyPlan p = new StudyPlan();
        p.setUserId(userId);
        p.setPlanDate(today);
        p.setTaskType("custom");
        p.setTitle(title);
        p.setDescription(desc);
        p.setTargetCount(target);
        p.setDoneCount(0);
        p.setStatus(0);
        p.setSortNo(maxSort + 1);
        p.setCreateTime(now);
        p.setUpdateTime(now);
        studyPlanMapper.insert(p);
        return new PlanTaskVO(p.getId(), p.getTaskType(), p.getTitle(), p.getDescription(), target, 0, false, "custom", null);
    }

    /** 自定义学习计划手动打卡完成 */
    public void completeCustomPlan(Long userId, Long planId) {
        StudyPlan p = planId == null ? null : studyPlanMapper.selectById(planId);
        if (p == null || !java.util.Objects.equals(p.getUserId(), userId)) {
            throw new BusinessException(404, "计划任务不存在");
        }
        if (!"custom".equals(p.getTaskType())) {
            throw new BusinessException("自动计划任务按学习记录统计进度，无需手动打卡");
        }
        if (p.getStatus() != null && p.getStatus() == 1) {
            return;
        }
        p.setStatus(1);
        p.setDoneCount(1);
        p.setUpdateTime(LocalDateTime.now());
        studyPlanMapper.updateById(p);
    }

    // ------------------------------------------------------------------ 公共统计

    private int countPendingWrong(Long userId) {
        Long count = wrongQuestionMapper.selectCount(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId).eq(WrongQuestion::getStatus, 0));
        return count == null ? 0 : count.intValue();
    }

    private int countDueReview(Long userId, Long subjectId) {
        Long count = wrongQuestionMapper.selectCount(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId).eq(WrongQuestion::getStatus, 0)
                .eq(subjectId != null, WrongQuestion::getSubjectId, subjectId)
                .and(w -> w.isNull(WrongQuestion::getNextReviewTime).or().le(WrongQuestion::getNextReviewTime, LocalDateTime.now())));
        return count == null ? 0 : count.intValue();
    }

    private int countFavorite(Long userId) {
        Long count = favoriteMapper.selectCount(new LambdaQueryWrapper<Favorite>().eq(Favorite::getUserId, userId));
        return count == null ? 0 : count.intValue();
    }

    public static BigDecimal pct(int part, int total) {
        if (total <= 0) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(part * 100.0 / total).setScale(1, RoundingMode.HALF_UP);
    }
}
