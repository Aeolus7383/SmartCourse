export interface Field {
  key: string;
  label: string;
  type?:
    | "boolean"
    | "number"
    | "date"
    | "datetime"
    | "select"
    | "reference"
    | "text"
    | "password";
  source?: string;
  options?: [string, string][];
  max?: number;
}
const code: Field = { key: "code", label: "编码", max: 32 },
  name: Field = { key: "name", label: "名称", max: 100 },
  enabled: Field = { key: "enabled", label: "启用", type: "boolean" };
const link = (key: string, label: string, source: string): Field => ({
  key,
  label,
  source,
  type: "reference",
});
const account: Field[] = [
  { key: "username", label: "登录账号", max: 64 },
  { key: "displayName", label: "姓名", max: 80 },
  { key: "password", label: "登录密码", type: "password" },
];
export const fields: Record<string, Field[]> = {
  colleges: [code, name, enabled],
  majors: [code, name, link("collegeId", "所属学院", "colleges"), enabled],
  classes: [code, name, link("majorId", "所属专业", "majors"), enabled],
  categories: [code, name, enabled],
  students: [
    ...account,
    { key: "studentNo", label: "学号", max: 32 },
    link("classId", "行政班级", "classes"),
    enabled,
  ],
  teachers: [
    ...account,
    { key: "teacherNo", label: "工号", max: 32 },
    link("collegeId", "学院", "colleges"),
    enabled,
  ],
  courses: [
    code,
    name,
    link("categoryId", "课程分类", "categories"),
    {
      key: "kind",
      label: "课程类型",
      type: "select",
      options: [
        ["REQUIRED", "必修"],
        ["ELECTIVE", "选修"],
      ],
    },
    { key: "credits", label: "学分", type: "number" },
    { key: "description", label: "课程简介", type: "text", max: 1500 },
    enabled,
  ],
  terms: [
    code,
    name,
    { key: "weekOneMonday", label: "第一教学周周一", type: "date" },
    { key: "weekCount", label: "学期周数", type: "number", max: 53 },
    { key: "opensAt", label: "选课开始（北京时间）", type: "datetime" },
    { key: "closesAt", label: "选课结束（北京时间）", type: "datetime" },
  ],
  sections: [
    code,
    link("termId", "开课学期", "terms"),
    link("courseId", "课程", "courses"),
    link("teacherId", "授课教师", "teachers"),
    { key: "capacity", label: "容量", type: "number" },
    {
      key: "status",
      label: "开设状态",
      type: "select",
      options: [
        ["DRAFT", "草稿"],
        ["OPEN", "开放"],
        ["CLOSED", "关闭"],
      ],
    },
  ],
  announcements: [
    { key: "title", label: "标题", max: 120 },
    { key: "body", label: "公告正文", type: "text", max: 8000 },
    { key: "published", label: "发布", type: "boolean" },
  ],
};
