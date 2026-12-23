package com.example.prep_exam_system_backend.service;

import cn.dev33.satoken.secure.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.prep_exam_system_backend.dto.PracticeDtos.OptionVO;
import com.example.prep_exam_system_backend.common.AnswerGrader;
import com.example.prep_exam_system_backend.entity.Announcement;
import com.example.prep_exam_system_backend.entity.Chapter;
import com.example.prep_exam_system_backend.entity.ExamAnswer;
import com.example.prep_exam_system_backend.entity.ExamMajor;
import com.example.prep_exam_system_backend.entity.ExamPaper;
import com.example.prep_exam_system_backend.entity.ExamPaperQuestion;
import com.example.prep_exam_system_backend.entity.ExamRecord;
import com.example.prep_exam_system_backend.entity.Favorite;
import com.example.prep_exam_system_backend.entity.StudyRecord;
import com.example.prep_exam_system_backend.entity.KnowledgePoint;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.entity.Subject;
import com.example.prep_exam_system_backend.entity.TeachingClass;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.mapper.AnnouncementMapper;
import com.example.prep_exam_system_backend.mapper.ExamAnswerMapper;
import com.example.prep_exam_system_backend.mapper.ExamMajorMapper;
import com.example.prep_exam_system_backend.mapper.ExamPaperMapper;
import com.example.prep_exam_system_backend.mapper.ExamPaperQuestionMapper;
import com.example.prep_exam_system_backend.mapper.ExamRecordMapper;
import com.example.prep_exam_system_backend.mapper.FavoriteMapper;
import com.example.prep_exam_system_backend.mapper.StudyRecordMapper;
import com.example.prep_exam_system_backend.mapper.ChapterMapper;
import com.example.prep_exam_system_backend.mapper.KnowledgePointMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import com.example.prep_exam_system_backend.mapper.SubjectMapper;
import com.example.prep_exam_system_backend.mapper.TeachingClassMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 启动初始化：内置管理员/演示账号 + 专升本示例题库（仅在对应数据为空时写入）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final UserMapper userMapper;
    private final SubjectMapper subjectMapper;
    private final ChapterMapper chapterMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final QuestionMapper questionMapper;
    private final AnnouncementMapper announcementMapper;
    private final ExamRecordMapper examRecordMapper;
    private final ExamMajorMapper examMajorMapper;
    private final ExamPaperMapper examPaperMapper;
    private final ExamPaperQuestionMapper examPaperQuestionMapper;
    private final ExamAnswerMapper examAnswerMapper;
    private final FavoriteMapper favoriteMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final PracticeService practiceService;
    private final QuestionSupport questionSupport;
    private final MetaService metaService;
    private final TeachingClassMapper teachingClassMapper;
    private final JsonMapper jsonMapper;

    @Value("${app.seed.enabled:true}")
    private boolean seedEnabled;

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        User admin = ensureAccount("admin", "123456", "系统管理员", "admin", null, null, 30);
        User teacher = ensureAccount("teacher", "123456", "教学老师", "teacher", null, "公共课教研室", 30);
        // 演示学生的考试日期同样按「考试年份 → 系统自动判定」生成：4 月之后注册默认报下一年
        int demoExamYear = LocalDate.now().getMonthValue() <= 4 ? LocalDate.now().getYear() : LocalDate.now().getYear() + 1;
        User student = ensureAccount("student", "123456", "备考同学", "student",
                com.example.prep_exam_system_backend.common.ExamCalendar.examDate(demoExamYear), "计算机科学与技术", 20);
        ensureNotices();
        ensureDefaultClass(teacher, student);

        if (!seedEnabled) {
            metaService.evictSubjects();
            return;
        }
        Long subjectCount = subjectMapper.selectCount(null);
        if (subjectCount != null && subjectCount > 0) {
            log.info("已存在科目与题库数据，跳过示例题库初始化");
            // 题库由 SQL 脚本初始化时，演示学生还没有答题/模考记录，这里补写一份，保证学情分析与 3D 星图首屏有数据
            ensureMajorsAndPapers();
            metaService.evictSubjects();
            return;
        }
        try (InputStream in = new ClassPathResource("seed/seed-data.json").getInputStream()) {
            JsonNode root = jsonMapper.readTree(in);
            LocalDateTime now = LocalDateTime.now();
            int questionTotal = 0;
            for (JsonNode sn : root.path("subjects")) {
                Subject subject = new Subject();
                subject.setId(sn.path("id").asLong());
                subject.setName(sn.path("name").asText());
                subject.setCode(sn.path("code").asText());
                subject.setDescription(sn.path("description").asText(null));
                subject.setColor(sn.path("color").asText("#6366f1"));
                subject.setSortNo(subjectMapper.selectCount(null).intValue() + 1);
                subject.setCreateTime(now);
                subjectMapper.insert(subject);

                int chapterSort = 0;
                for (JsonNode cn : sn.path("chapters")) {
                    Chapter chapter = new Chapter();
                    chapter.setId(cn.path("id").asLong());
                    chapter.setSubjectId(subject.getId());
                    chapter.setName(cn.path("name").asText());
                    chapter.setDescription(cn.path("description").asText(null));
                    chapter.setSortNo(++chapterSort);
                    chapter.setCreateTime(now);
                    chapterMapper.insert(chapter);

                    int kpSort = 0;
                    for (JsonNode kn : cn.path("knowledgePoints")) {
                        KnowledgePoint kp = new KnowledgePoint();
                        kp.setId(kn.path("id").asLong());
                        kp.setSubjectId(subject.getId());
                        kp.setChapterId(chapter.getId());
                        kp.setName(kn.path("name").asText());
                        kp.setDescription(kn.path("description").asText(null));
                        kp.setSortNo(++kpSort);
                        kp.setCreateTime(now);
                        knowledgePointMapper.insert(kp);
                    }

                    for (JsonNode qn : cn.path("questions")) {
                        int type = qn.path("type").asInt();
                        Question q = new Question();
                        q.setId(qn.path("id").asLong());
                        q.setSubjectId(subject.getId());
                        q.setChapterId(chapter.getId());
                        q.setKpId(qn.path("kpId").asLong());
                        q.setQuestionType(type);
                        q.setDifficulty(qn.path("difficulty").asInt(3));
                        q.setStem(qn.path("stem").asText());
                        q.setAnswer(qn.path("answer").asText());
                        q.setAnalysis(qn.path("analysis").asText(null));
                        q.setOptionsJson(questionSupport.writeOptions(parseOptions(qn.path("options"), type)));
                        List<String> tags = new ArrayList<>();
                        for (JsonNode tn : qn.path("tags")) {
                            tags.add(tn.asText());
                        }
                        q.setTags(questionSupport.joinTags(tags));
                        q.setSource(qn.path("source").asText(null));
                        q.setStatus(1);
                        q.setCreatorId(admin.getId());
                        q.setCreateTime(now);
                        q.setUpdateTime(now);
                        questionMapper.insert(q);
                        questionTotal++;
                    }
                }
            }
            log.info("示例题库初始化完成：{} 个科目，{} 道题目", root.path("subjects").size(), questionTotal);
            // 清除启动期间可能产生的空科目缓存
            metaService.evictSubjects();
        }
        ensureMajorsAndPapers();
    }

    /** 专业对照表（exam_major）与套卷（exam_paper / exam_paper_question）初始化：表为空时从 seed-data.json 写入 */
    private void ensureMajorsAndPapers() {
        try (InputStream in = new ClassPathResource("seed/seed-data.json").getInputStream()) {
            JsonNode root = jsonMapper.readTree(in);
            LocalDateTime now = LocalDateTime.now();
            Long majorCount = examMajorMapper.selectCount(null);
            if (majorCount == null || majorCount == 0) {
                int n = 0;
                for (JsonNode mn : root.path("majors")) {
                    ExamMajor m = new ExamMajor();
                    m.setId(mn.path("id").asLong());
                    m.setCategory(mn.path("category").asText());
                    m.setName(mn.path("name").asText());
                    m.setMajors(mn.path("majors").asText());
                    m.setExam1SubjectId(mn.hasNonNull("exam1SubjectId") ? mn.path("exam1SubjectId").asLong() : null);
                    m.setExam1Name(mn.path("exam1Name").asText());
                    m.setExam2SubjectId(mn.hasNonNull("exam2SubjectId") ? mn.path("exam2SubjectId").asLong() : null);
                    m.setExam2Name(mn.path("exam2Name").asText());
                    m.setSortNo(mn.path("sortNo").asInt(0));
                    m.setCreateTime(now);
                    examMajorMapper.insert(m);
                    n++;
                }
                log.info("专业对照表初始化完成：{} 个专业门类", n);
            }
            Long paperCount = examPaperMapper.selectCount(null);
            if (paperCount == null || paperCount == 0) {
                int pn = 0;
                int qn = 0;
                for (JsonNode pnode : root.path("papers")) {
                    ExamPaper paper = new ExamPaper();
                    paper.setId(pnode.path("id").asLong());
                    paper.setTitle(pnode.path("title").asText());
                    paper.setSubjectId(pnode.path("subjectId").asLong());
                    paper.setPaperType(pnode.path("paperType").asText("mock"));
                    paper.setDurationMin(pnode.path("durationMin").asInt(60));
                    paper.setTotalScore(new BigDecimal(pnode.path("totalScore").asText("100")));
                    paper.setQuestionCount(pnode.path("questionCount").asInt(0));
                    paper.setDescription(pnode.path("description").asText(null));
                    paper.setSortNo(pnode.path("sortNo").asInt(0));
                    paper.setStatus(1);
                    paper.setCreateTime(now);
                    examPaperMapper.insert(paper);
                    pn++;
                    for (JsonNode item : pnode.path("questions")) {
                        ExamPaperQuestion pq = new ExamPaperQuestion();
                        pq.setId(paper.getId() * 1000 + item.path("orderNo").asInt());
                        pq.setPaperId(paper.getId());
                        pq.setQuestionId(item.path("questionId").asLong());
                        pq.setOrderNo(item.path("orderNo").asInt());
                        pq.setScore(new BigDecimal(item.path("score").asText()));
                        examPaperQuestionMapper.insert(pq);
                        qn++;
                    }
                }
                log.info("套卷初始化完成：{} 套，共 {} 道题", pn, qn);
            }
        } catch (Exception e) {
            log.warn("专业对照/套卷初始化跳过：{}", e.getMessage());
        }
    }

    private List<OptionVO> parseOptions(JsonNode optionsNode, int type) {
        if (type == 3) {
            return List.of(new OptionVO("A", "正确"), new OptionVO("B", "错误"));
        }
        if (type == 4 || optionsNode == null || !optionsNode.isArray()) {
            return List.of();
        }
        List<OptionVO> list = new ArrayList<>();
        char seq = 'A';
        for (JsonNode on : optionsNode) {
            String raw = on.asText().trim();
            String key = String.valueOf(seq);
            String text = raw;
            int dot = raw.indexOf('.');
            if (dot == 1 && Character.isLetter(raw.charAt(0))) {
                key = raw.substring(0, 1).toUpperCase(Locale.ROOT);
                text = raw.substring(2).trim();
            }
            list.add(new OptionVO(key, text));
            seq++;
        }
        return list;
    }

    private void ensureNotices() {
        Long count = announcementMapper.selectCount(null);
        if (count != null && count > 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        createNotice("欢迎使用河北专升本智能备考系统", "本系统按 2026 年河北专升本最新考试设置构建：公共文化课为政治、英语（各 100 分、60 分钟），理工类（理工 1~5）专业考核科目为高等数学（一）与专业考核科目（各 150 分、90 分钟），总分 500 分。学生端可智能刷题、模拟考试、错题复盘与学情分析；教师端维护题库并跟踪学情；管理员端管理账号与角色。", "system", "all", "系统管理员", 1, now);
        createNotice("河北专升本阶段模考安排", "河北专升本总分 500 分：政治 100 分、英语 100 分、专业考核科目 1 与科目 2 各 150 分。建议本周完成两套限时模考：一套政治 + 英语（各 60 分钟），一套高等数学（一）+ 信息技术概论（各 90 分钟）。交卷后请及时查看逐题解析，并把错题加入错题本与学习计划。", "exam", "student", "教学老师", 0, now);
        createNotice("题库更新说明（河北专升本版）", "题库已按 2026 年河北专升本考试说明重写：政治、英语、高等数学（一）、信息技术概论 4 个科目，共 25 章、46 个知识点、180 道练习题。教师可在题库管理中按章节、知识点筛选与维护，下架题目不会删除历史答题记录。", "course", "teacher", "教学老师", 0, now);
        log.info("站内公告初始化完成：3 条");
    }

    private void createNotice(String title, String content, String type, String targetRole, String creator, int top, LocalDateTime now) {
        Announcement a = new Announcement();
        a.setTitle(title);
        a.setContent(content);
        a.setType(type);
        a.setTargetRole(targetRole);
        a.setCreatorName(creator);
        a.setTopFlag(top);
        a.setStatus(1);
        a.setCreateTime(now);
        a.setUpdateTime(now);
        announcementMapper.insert(a);
    }

    private User ensureAccount(String username, String rawPassword, String nickname, String role,
                               LocalDate examDate, String targetMajor, int dailyGoal) {
        User existing = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (existing != null) {
            return existing;
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(BCrypt.hashpw(rawPassword, BCrypt.gensalt(10)));
        user.setNickname(nickname);
        user.setRole(role);
        user.setExamDate(examDate);
        user.setTargetMajor(targetMajor);
        user.setDailyGoal(dailyGoal);
        user.setStatus(1);
        LocalDateTime now = LocalDateTime.now();
        user.setCreateTime(now);
        user.setUpdateTime(now);
        userMapper.insert(user);
        log.info("已初始化账号：{} / {}", username, rawPassword);
        return user;
    }

    /** 首次启动初始化一个默认教学班（仅做班级归属，不伪造任何学习记录） */
    private void ensureDefaultClass(User teacher, User student) {
        if (teachingClassMapper == null) return;
        Long count = teachingClassMapper.selectCount(null);
        if (count != null && count > 0) return;
        TeachingClass c = new TeachingClass();
        c.setName("2026 计算机一班");
        c.setDescription("默认教学班，可在教师端「班级管理」中调整");
        c.setTeacherId(teacher.getId());
        c.setStatus(1);
        c.setCreateTime(LocalDateTime.now());
        teachingClassMapper.insert(c);
        if (student != null && student.getClassId() == null) {
            student.setClassId(c.getId());
            userMapper.updateById(student);
        }
        log.info("默认教学班初始化完成：{}", c.getName());
    }
}
