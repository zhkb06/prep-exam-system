-- ============================================================================
-- 本地开发联调使用（H2 数据库 Oracle 兼容模式），生产环境请使用 db/schema-oracle.sql
-- ============================================================================
CREATE TABLE IF NOT EXISTS sys_user (
    id           BIGINT       PRIMARY KEY,
    username     VARCHAR(50)  NOT NULL UNIQUE,
    password     VARCHAR(100) NOT NULL,
    nickname     VARCHAR(50),
    role         VARCHAR(20)  DEFAULT 'student' NOT NULL,
    avatar       VARCHAR(255),
    exam_date    DATE,
    target_major VARCHAR(100),
    class_id     BIGINT,
    daily_goal   INT          DEFAULT 20 NOT NULL,
    status       INT          DEFAULT 1 NOT NULL,
    create_time  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL,
    update_time  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS subject (
    id          BIGINT      PRIMARY KEY,
    name        VARCHAR(50) NOT NULL,
    code        VARCHAR(30) NOT NULL UNIQUE,
    description VARCHAR(500),
    color       VARCHAR(20),
    sort_no     INT         DEFAULT 0 NOT NULL,
    create_time TIMESTAMP   DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS chapter (
    id          BIGINT       PRIMARY KEY,
    subject_id  BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    sort_no     INT          DEFAULT 0 NOT NULL,
    create_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_chapter_subject ON chapter (subject_id);

CREATE TABLE IF NOT EXISTS knowledge_point (
    id          BIGINT       PRIMARY KEY,
    subject_id  BIGINT       NOT NULL,
    chapter_id  BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    sort_no     INT          DEFAULT 0 NOT NULL,
    create_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_kp_subject ON knowledge_point (subject_id);
CREATE INDEX IF NOT EXISTS idx_kp_chapter ON knowledge_point (chapter_id);

CREATE TABLE IF NOT EXISTS question (
    id            BIGINT        PRIMARY KEY,
    subject_id    BIGINT        NOT NULL,
    chapter_id    BIGINT        NOT NULL,
    kp_id         BIGINT        NOT NULL,
    question_type INT           NOT NULL,
    difficulty    INT           DEFAULT 3 NOT NULL,
    stem          VARCHAR(2000) NOT NULL,
    options_json  CLOB,
    answer        VARCHAR(500)  NOT NULL,
    analysis      CLOB,
    tags          VARCHAR(500),
    source        VARCHAR(200),
    status        INT           DEFAULT 1 NOT NULL,
    creator_id    BIGINT,
    create_time   TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    update_time   TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_question_subject ON question (subject_id);
CREATE INDEX IF NOT EXISTS idx_question_chapter ON question (chapter_id);
CREATE INDEX IF NOT EXISTS idx_question_kp ON question (kp_id);

CREATE TABLE IF NOT EXISTS study_record (
    id           BIGINT       PRIMARY KEY,
    user_id      BIGINT       NOT NULL,
    question_id  BIGINT       NOT NULL,
    subject_id   BIGINT       NOT NULL,
    chapter_id   BIGINT,
    kp_id        BIGINT,
    user_answer  VARCHAR(500),
    is_correct   INT          NOT NULL,
    duration_sec INT          DEFAULT 0 NOT NULL,
    answer_mode  VARCHAR(20)  NOT NULL,
    create_time  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_record_user_time ON study_record (user_id, create_time);
CREATE INDEX IF NOT EXISTS idx_record_user_kp ON study_record (user_id, kp_id);
CREATE INDEX IF NOT EXISTS idx_record_user_subject ON study_record (user_id, subject_id);

CREATE TABLE IF NOT EXISTS wrong_question (
    id               BIGINT    PRIMARY KEY,
    user_id          BIGINT    NOT NULL,
    question_id      BIGINT    NOT NULL,
    subject_id       BIGINT    NOT NULL,
    kp_id            BIGINT,
    wrong_count      INT       DEFAULT 1 NOT NULL,
    review_stage     INT       DEFAULT 0 NOT NULL,
    mastery          INT       DEFAULT 0 NOT NULL,
    status           INT       DEFAULT 0 NOT NULL,
    last_wrong_time  TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    next_review_time TIMESTAMP,
    create_time      TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    update_time      TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uk_wrong_user_question UNIQUE (user_id, question_id)
);
CREATE INDEX IF NOT EXISTS idx_wrong_user_status ON wrong_question (user_id, status);

CREATE TABLE IF NOT EXISTS favorite (
    id          BIGINT    PRIMARY KEY,
    user_id     BIGINT    NOT NULL,
    question_id BIGINT    NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uk_favorite_user_question UNIQUE (user_id, question_id)
);
CREATE INDEX IF NOT EXISTS idx_favorite_user ON favorite (user_id);

CREATE TABLE IF NOT EXISTS exam_record (
    id            BIGINT       PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    subject_id    BIGINT,
    paper_id      BIGINT,
    title         VARCHAR(200) NOT NULL,
    total_count   INT          NOT NULL,
    correct_count INT          DEFAULT 0 NOT NULL,
    total_score   DECIMAL(5,1) DEFAULT 100.0 NOT NULL,
    score         DECIMAL(5,1) DEFAULT 0 NOT NULL,
    duration_min  INT          NOT NULL,
    used_sec      INT          DEFAULT 0 NOT NULL,
    status        INT          DEFAULT 0 NOT NULL,
    start_time    TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL,
    submit_time   TIMESTAMP,
    create_time   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_exam_user ON exam_record (user_id, start_time);
ALTER TABLE exam_record ADD COLUMN IF NOT EXISTS paper_id BIGINT;

CREATE TABLE IF NOT EXISTS exam_answer (
    id          BIGINT       PRIMARY KEY,
    exam_id     BIGINT       NOT NULL,
    user_id     BIGINT       NOT NULL,
    question_id BIGINT       NOT NULL,
    order_no    INT          NOT NULL,
    user_answer VARCHAR(500),
    is_correct  INT,
    score       DECIMAL(5,1),
    create_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_exam_answer_exam ON exam_answer (exam_id);

CREATE TABLE IF NOT EXISTS knowledge_mastery (
    id            BIGINT       PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    kp_id         BIGINT       NOT NULL,
    subject_id    BIGINT       NOT NULL,
    total_count   INT          DEFAULT 0 NOT NULL,
    correct_count INT          DEFAULT 0 NOT NULL,
    mastery_score DECIMAL(5,1) DEFAULT 0 NOT NULL,
    create_time   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL,
    update_time   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uk_mastery_user_kp UNIQUE (user_id, kp_id)
);
CREATE INDEX IF NOT EXISTS idx_mastery_user_subject ON knowledge_mastery (user_id, subject_id);

CREATE TABLE IF NOT EXISTS study_plan (
    id           BIGINT       PRIMARY KEY,
    user_id      BIGINT       NOT NULL,
    plan_date    DATE         NOT NULL,
    task_type    VARCHAR(20)  NOT NULL,
    title        VARCHAR(100) NOT NULL,
    description  VARCHAR(500),
    subject_id   BIGINT,
    target_count INT          DEFAULT 0 NOT NULL,
    done_count   INT          DEFAULT 0 NOT NULL,
    status       INT          DEFAULT 0 NOT NULL,
    sort_no      INT          DEFAULT 0 NOT NULL,
    create_time  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL,
    update_time  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uk_plan_user_date_type UNIQUE (user_id, plan_date, task_type)
);

-- ---------------- 通知公告 ----------------
CREATE TABLE IF NOT EXISTS announcement (
    id           BIGINT       PRIMARY KEY,
    title        VARCHAR(200) NOT NULL,
    content      CLOB         NOT NULL,
    type         VARCHAR(20)  DEFAULT 'notice' NOT NULL,
    target_role  VARCHAR(20)  DEFAULT 'all' NOT NULL,
    creator_id   BIGINT,
    creator_name VARCHAR(50),
    top_flag     INT          DEFAULT 0 NOT NULL,
    status       INT          DEFAULT 1 NOT NULL,
    create_time  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL,
    update_time  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_announcement_role ON announcement (status, target_role, create_time);

CREATE TABLE IF NOT EXISTS announcement_read (
    id             BIGINT    PRIMARY KEY,
    announcement_id BIGINT   NOT NULL,
    user_id        BIGINT    NOT NULL,
    read_time      TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uk_announcement_read UNIQUE (announcement_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_announcement_read_user ON announcement_read (user_id);

-- ---------------- 操作审计日志 ----------------
CREATE TABLE IF NOT EXISTS operation_log (
    id          BIGINT       PRIMARY KEY,
    user_id     BIGINT,
    username    VARCHAR(50),
    role        VARCHAR(20),
    module      VARCHAR(50)  NOT NULL,
    action      VARCHAR(50)  NOT NULL,
    target      VARCHAR(200),
    detail      CLOB,
    ip          VARCHAR(64),
    create_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_operation_log_time ON operation_log (create_time);
CREATE INDEX IF NOT EXISTS idx_operation_log_module ON operation_log (module, create_time);

CREATE TABLE IF NOT EXISTS exam_paper (
    id             BIGINT       PRIMARY KEY,
    title          VARCHAR(200) NOT NULL,
    subject_id     BIGINT       NOT NULL,
    paper_type     VARCHAR(20)  DEFAULT 'mock' NOT NULL,
    duration_min   INT          DEFAULT 60 NOT NULL,
    total_score    DECIMAL(6,1) DEFAULT 100.0 NOT NULL,
    question_count INT          DEFAULT 0 NOT NULL,
    description    VARCHAR(500),
    sort_no        INT          DEFAULT 0 NOT NULL,
    status         INT          DEFAULT 1 NOT NULL,
    create_time    TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_exam_paper_subject ON exam_paper (subject_id, sort_no);

CREATE TABLE IF NOT EXISTS exam_paper_question (
    id          BIGINT       PRIMARY KEY,
    paper_id    BIGINT       NOT NULL,
    question_id BIGINT       NOT NULL,
    order_no    INT          NOT NULL,
    score       DECIMAL(5,1) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_exam_paper_q_paper ON exam_paper_question (paper_id, order_no);

CREATE TABLE IF NOT EXISTS exam_major (
    id               BIGINT       PRIMARY KEY,
    category         VARCHAR(50)  NOT NULL,
    name             VARCHAR(100) NOT NULL,
    majors           VARCHAR(2000),
    exam1_subject_id BIGINT,
    exam1_name       VARCHAR(100) NOT NULL,
    exam2_subject_id BIGINT,
    exam2_name       VARCHAR(100) NOT NULL,
    sort_no          INT          DEFAULT 0 NOT NULL,
    create_time      TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS teaching_class (
    id          BIGINT       PRIMARY KEY,
    name        VARCHAR(50)  NOT NULL,
    description VARCHAR(200),
    teacher_id  BIGINT       NOT NULL,
    status      INT          DEFAULT 1 NOT NULL,
    create_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_class_teacher ON teaching_class (teacher_id);

CREATE TABLE IF NOT EXISTS assignment (
    id           BIGINT        PRIMARY KEY,
    class_id     BIGINT        NOT NULL,
    teacher_id   BIGINT        NOT NULL,
    title        VARCHAR(80)   NOT NULL,
    description  VARCHAR(500),
    subject_id   BIGINT,
    paper_id     BIGINT,
    question_ids CLOB,
    total_count  INT           DEFAULT 0 NOT NULL,
    total_score  DECIMAL(6,1)  DEFAULT 100.0 NOT NULL,
    due_time     TIMESTAMP     NOT NULL,
    status       INT           DEFAULT 1 NOT NULL,
    create_time  TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    update_time  TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_assign_class ON assignment (class_id, create_time);

CREATE TABLE IF NOT EXISTS assignment_submission (
    id            BIGINT        PRIMARY KEY,
    assignment_id BIGINT        NOT NULL,
    student_id    BIGINT        NOT NULL,
    score         DECIMAL(6,1)  DEFAULT 0 NOT NULL,
    correct_count INT           DEFAULT 0 NOT NULL,
    total_count   INT           DEFAULT 0 NOT NULL,
    answers_json  CLOB,
    status        INT           DEFAULT 1 NOT NULL,
    submit_time   TIMESTAMP,
    create_time   TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uk_submission_assign_student UNIQUE (assignment_id, student_id)
);
CREATE INDEX IF NOT EXISTS idx_submission_student ON assignment_submission (student_id);
