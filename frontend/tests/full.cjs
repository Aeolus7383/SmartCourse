const { chromium } = require("playwright-core");
const fs = require("node:fs/promises");
(async () => {
  const browser = await chromium.launch({
    executablePath:
      "C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe",
    headless: true,
  });
  const errors = [];
  try {
    await fs.mkdir("../docs/screenshots", { recursive: true });
    const p = await browser.newPage({
      viewport: { width: 1440, height: 1000 },
      locale: "zh-CN",
    });
    p.on("pageerror", (e) => errors.push(e.message));
    p.on("response", (r) => {
      if (r.url().includes("/api/") && r.status() >= 500)
        errors.push(r.url() + " " + r.status());
    });
    async function login(user) {
      await p.goto("http://127.0.0.1:5173/login");
      await p.locator("#username").fill(user);
      await p.locator("#password").fill("SmartCourseDemo26!");
      await p.getByRole("button", { name: "登录", exact: true }).click();
      await p.waitForURL("**/home");
      await p.waitForTimeout(600);
    }
    async function visit(path) {
      await p.goto("http://127.0.0.1:5173/" + path);
      await p.locator(".page-title").waitFor();
      await p.waitForTimeout(650);
    }
    async function shot(name) {
      await p.screenshot({
        path: "../docs/screenshots/" + name + ".png",
        fullPage: true,
      });
    }
    await login("student_an");
    await shot("student-home");
    await visit("catalog");
    await p.locator("article.card").nth(3).waitFor();
    await shot("student-catalog");
    await p.getByPlaceholder("搜索课程名称").fill("Java");
    await p.getByRole("button", { name: "查询课程" }).click();
    await p.waitForFunction(
      () => document.querySelectorAll("article.card").length === 2,
    );
    await visit("enrollments");
    await p.getByRole("button", { name: "申请调课" }).first().click();
    await p.getByRole("dialog").waitFor();
    await p.getByRole("button", { name: "关闭", exact: true }).last().click();
    await visit("timetable");
    await p.getByRole("button", { name: "上一周" }).click();
    await p.locator(".lesson").first().waitFor();
    await shot("student-timetable");
    await visit("transfers");
    await shot("student-transfers");
    await visit("notices");
    await p.getByRole("button", { name: "演示学期选课开放" }).click();
    await p.getByRole("dialog").waitFor();
    await login("teacher_he");
    for (const path of [
      "teaching",
      "timetable",
      "transfers",
      "notices",
      "profile",
    ])
      await visit(path);
    await visit("transfers");
    await p.getByRole("button", { name: "审核", exact: true }).first().click();
    await p.getByRole("dialog").waitFor();
    await shot("teacher-review");
    await login("admin_demo");
    await p.locator("canvas").first().waitFor();
    await shot("admin-dashboard");
    for (const name of [
      "students",
      "teachers",
      "colleges",
      "majors",
      "classes",
      "categories",
      "courses",
      "terms",
      "sections",
      "announcements",
    ]) {
      await visit("manage/" + name);
      await p
        .getByRole("button", { name: "编辑", exact: true })
        .first()
        .click();
      await p.getByRole("dialog").waitFor();
      await p.getByRole("button", { name: "保存", exact: true }).click();
      await p.getByRole("dialog").waitFor({ state: "hidden" });
    }
    await visit("manage/colleges");
    await p.getByRole("button", { name: "新增", exact: true }).click();
    await p.locator("#field-code").fill("GUI_" + Date.now());
    await p.locator("#field-name").fill("界面验证学院");
    await p.getByRole("button", { name: "保存", exact: true }).click();
    await p.getByRole("dialog").waitFor({ state: "hidden" });
    const row = p.getByRole("row").filter({ hasText: "界面验证学院" });
    await row.getByRole("button", { name: "删除", exact: true }).click();
    await p.getByRole("button", { name: "确定", exact: true }).click();
    await row.waitFor({ state: "hidden" });
    await visit("enrollments");
    await visit("transfers");
    await p.setViewportSize({ width: 390, height: 844 });
    await visit("home");
    await shot("mobile-dashboard");
    if (errors.length) throw Error(errors.join("\n"));
    console.log(
      "PASS: student search, timetable, notices, transfer form; teacher review; admin charts, ten edit/save forms, create/delete; mobile; zero page or server errors.",
    );
  } finally {
    await browser.close();
  }
})().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
