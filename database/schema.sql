-- SmartCourse / MySQL 8.0.16+ / InnoDB
-- Select an empty project database first. Stop on the first error.
SET NAMES utf8mb4;

CREATE TABLE college (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE major (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    college_id BIGINT NOT NULL,
    FOREIGN KEY (college_id) REFERENCES college(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE academic_class (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    major_id BIGINT NOT NULL,
    FOREIGN KEY (major_id) REFERENCES major(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE account (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    username VARCHAR(64) NOT NULL UNIQUE,
    password_hash CHAR(60) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    role ENUM('STUDENT','TEACHER','ADMIN') NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    token_version INT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE student (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    student_no VARCHAR(32) NOT NULL UNIQUE,
    account_id BIGINT NOT NULL UNIQUE,
    class_id BIGINT NOT NULL,
    FOREIGN KEY (account_id) REFERENCES account(id),
    FOREIGN KEY (class_id) REFERENCES academic_class(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE teacher (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    teacher_no VARCHAR(32) NOT NULL UNIQUE,
    account_id BIGINT NOT NULL UNIQUE,
    college_id BIGINT NOT NULL,
    FOREIGN KEY (account_id) REFERENCES account(id),
    FOREIGN KEY (college_id) REFERENCES college(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE category (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE course (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    category_id BIGINT NOT NULL,
    kind ENUM('REQUIRED','ELECTIVE') NOT NULL,
    credits DECIMAL(4,1) NOT NULL CHECK (credits > 0),
    description VARCHAR(1500) NOT NULL,
    FOREIGN KEY (category_id) REFERENCES category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE term (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    week_one_monday DATE NOT NULL,
    week_count TINYINT UNSIGNED NOT NULL CHECK (week_count BETWEEN 1 AND 53),
    opens_at DATETIME NOT NULL,
    closes_at DATETIME NOT NULL,
    CHECK (opens_at < closes_at),
    CHECK (WEEKDAY(week_one_monday) = 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE section (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    term_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    teacher_id BIGINT NOT NULL,
    code VARCHAR(32) NOT NULL,
    capacity INT NOT NULL CHECK (capacity > 0),
    status ENUM('DRAFT','OPEN','CLOSED') NOT NULL DEFAULT 'DRAFT',
    UNIQUE (term_id,code),
    UNIQUE (id,term_id,course_id),
    INDEX ix_section_catalog (term_id,status,course_id),
    INDEX ix_section_teacher (teacher_id,term_id),
    FOREIGN KEY (term_id) REFERENCES term(id),
    FOREIGN KEY (course_id) REFERENCES course(id),
    FOREIGN KEY (teacher_id) REFERENCES teacher(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE meeting (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    section_id BIGINT NOT NULL,
    weekday TINYINT UNSIGNED NOT NULL CHECK (weekday BETWEEN 1 AND 7),
    first_period TINYINT UNSIGNED NOT NULL,
    last_period TINYINT UNSIGNED NOT NULL,
    room VARCHAR(80) NOT NULL,
    CHECK (first_period >= 1 AND last_period >= first_period),
    FOREIGN KEY (section_id) REFERENCES section(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE meeting_week (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    meeting_id BIGINT NOT NULL,
    week_no TINYINT UNSIGNED NOT NULL CHECK (week_no BETWEEN 1 AND 53),
    UNIQUE (meeting_id,week_no),
    FOREIGN KEY (meeting_id) REFERENCES meeting(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE enrollment (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    student_id BIGINT NOT NULL,
    section_id BIGINT NOT NULL,
    term_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    entry_kind ENUM('SELECT','TRANSFER') NOT NULL,
    ended_at DATETIME(6) NULL,
    exit_kind ENUM('DROP','TRANSFER') NULL,
    active_slot TINYINT GENERATED ALWAYS AS (IF(ended_at IS NULL,1,NULL)) STORED,
    CHECK ((ended_at IS NULL) = (exit_kind IS NULL)),
    FOREIGN KEY (section_id,term_id,course_id) REFERENCES section(id,term_id,course_id),
    UNIQUE (student_id,term_id,course_id,active_slot),
    INDEX ix_roster (section_id,ended_at),
    INDEX ix_trend (term_id,entry_kind,created_at),
    FOREIGN KEY (student_id) REFERENCES student(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE transfer_request (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    source_enrollment_id BIGINT NOT NULL,
    target_section_id BIGINT NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status ENUM('PENDING','APPROVED','REJECTED','WITHDRAWN') NOT NULL DEFAULT 'PENDING',
    handled_by BIGINT NULL,
    handled_at DATETIME(6) NULL,
    opinion VARCHAR(500) NULL,
    new_enrollment_id BIGINT NULL UNIQUE,
    pending_slot TINYINT GENERATED ALWAYS AS (IF(status='PENDING',1,NULL)) STORED,
    UNIQUE (source_enrollment_id,pending_slot),
    CHECK ((status='PENDING' AND handled_by IS NULL AND handled_at IS NULL) OR
           (status<>'PENDING' AND handled_by IS NOT NULL AND handled_at IS NOT NULL)),
    CHECK ((status='APPROVED') = (new_enrollment_id IS NOT NULL)),
    INDEX ix_inbox (target_section_id,status,created_at),
    FOREIGN KEY (source_enrollment_id) REFERENCES enrollment(id),
    FOREIGN KEY (target_section_id) REFERENCES section(id),
    FOREIGN KEY (handled_by) REFERENCES account(id),
    FOREIGN KEY (new_enrollment_id) REFERENCES enrollment(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE notice (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    author_id BIGINT NOT NULL,
    audience ENUM('SYSTEM','SECTION','PERSONAL') NOT NULL,
    section_id BIGINT NULL,
    recipient_id BIGINT NULL,
    transfer_id BIGINT NULL UNIQUE,
    title VARCHAR(120) NOT NULL,
    body TEXT NOT NULL,
    published_at DATETIME(6) NULL,
    CHECK ((audience='SYSTEM' AND section_id IS NULL AND recipient_id IS NULL) OR
           (audience='SECTION' AND section_id IS NOT NULL AND recipient_id IS NULL) OR
           (audience='PERSONAL' AND section_id IS NULL AND recipient_id IS NOT NULL)),
    INDEX ix_notice_feed (audience,published_at),
    FOREIGN KEY (author_id) REFERENCES account(id),
    FOREIGN KEY (section_id) REFERENCES section(id),
    FOREIGN KEY (recipient_id) REFERENCES account(id),
    FOREIGN KEY (transfer_id) REFERENCES transfer_request(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
