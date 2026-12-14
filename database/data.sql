-- Run once after schema.sql in the dedicated demo database.
SET NAMES utf8mb4;
START TRANSACTION;
SET @demo_day = CURRENT_DATE();
SET @monday = DATE_SUB(DATE_SUB(@demo_day, INTERVAL WEEKDAY(@demo_day) DAY), INTERVAL 3 WEEK);

INSERT INTO college (id,code,name) VALUES
(1,'CS','计算机学院'),(2,'SCI','理学院');
INSERT INTO major (id,code,name,college_id) VALUES
(1,'SE','软件工程',1),(2,'MATH','应用数学',2);
INSERT INTO academic_class (id,code,name,major_id) VALUES
(1,'SE24A','软件工程一班',1),(2,'MA24A','应用数学一班',2);
INSERT INTO account (id,username,display_name,role,password_hash) VALUES
(1,'admin_demo','演示教务员','ADMIN','$2a$10$i9n0UFaFyuuZeDZUV3/4gOK0hnq1zL7CbjcyYEdN29ilRCyI104aC'),
(2,'teacher_lin','林老师','TEACHER','$2a$10$o7c6yHWZ08hiYjJ8Jx5aZeK2L6qC/8e7itTyK1Bhk93VUzWuHb0Lm'),
(3,'teacher_he','何老师','TEACHER','$2a$10$j0qK1OAVFtdyLkYzG7W/7.fC74CN0AIep.qwuk90/UyonEdUiSkPa'),
(4,'student_an','安同学','STUDENT','$2a$10$vw9.mmYr2366ZwW9PszxCOXuo9LQshjp32NwNsiF67R0DFvfKBoZG'),
(5,'student_xu','许同学','STUDENT','$2a$10$CyRNmUzIFE.iGvB6U6bJN.VQdGpulRoWtLgq5RB9HRPD.r3pCgS6C'),
(6,'student_lu','陆同学','STUDENT','$2a$10$WM9hu2PBTMSBsnekUjWRZeT5alhU7EiKX6ikCZfCpEA/av8iGXNT2');
INSERT INTO student (id,student_no,account_id,class_id) VALUES
(1,'S24001',4,1),(2,'S24002',5,1),(3,'S24003',6,2);
INSERT INTO teacher (id,teacher_no,account_id,college_id) VALUES
(1,'T001',2,1),(2,'T002',3,2);
INSERT INTO category (id,code,name) VALUES (1,'TECH','技术基础'),(2,'GEN','通识教育');
INSERT INTO course (id,code,name,category_id,kind,credits,description) VALUES
(1,'CS201','Java 程序设计',1,'REQUIRED',3.0,'从面向对象设计到数据库应用。'),
(2,'GE102','数据与社会',2,'ELECTIVE',1.5,'通过案例讨论数据的应用。'),
(3,'GE103','科学写作',2,'ELECTIVE',2.0,'文献阅读与学术表达。');
INSERT INTO term (id,code,name,week_one_monday,week_count,opens_at,closes_at) VALUES
(1,'DEMO','演示学期',@monday,16,@monday,DATE_ADD(@monday,INTERVAL 16 WEEK));
INSERT INTO section (id,term_id,course_id,teacher_id,code,capacity,status) VALUES
(1,1,1,1,'JAVA-A',24,'OPEN'),(2,1,1,2,'JAVA-B',2,'OPEN'),
(3,1,2,2,'DATA-A',20,'OPEN'),(4,1,3,1,'WRITE-A',20,'OPEN');
INSERT INTO meeting (id,section_id,weekday,first_period,last_period,room) VALUES
(1,1,1,1,2,'工科楼 201'),(2,2,3,3,4,'理科楼 302'),
(3,3,1,2,3,'理科楼 101'),(4,4,1,2,3,'工科楼 103');
INSERT INTO meeting_week (meeting_id,week_no)
WITH RECURSIVE weeks(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM weeks WHERE n<16)
SELECT m.id,w.n FROM meeting AS m CROSS JOIN weeks AS w
WHERE m.id=2 OR (m.id IN (1,3) AND MOD(w.n,2)=1) OR (m.id=4 AND MOD(w.n,2)=0);
INSERT INTO enrollment (id,student_id,section_id,term_id,course_id,entry_kind,created_at) VALUES
(1,1,1,1,1,'SELECT',DATE_SUB(@demo_day,INTERVAL 2 DAY)),
(2,3,2,1,1,'SELECT',DATE_SUB(@demo_day,INTERVAL 1 DAY));
INSERT INTO transfer_request (source_enrollment_id,target_section_id,reason)
VALUES (1,2,'希望调整到周三的教学班。');
INSERT INTO notice (author_id,audience,title,body,published_at) VALUES
(1,'SYSTEM','演示学期选课开放','请在课程大厅查看教学周和剩余名额。',CURRENT_TIMESTAMP(6));
COMMIT;
