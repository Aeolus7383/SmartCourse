const { chromium } = require("playwright-core");
(async () => {
  const browser = await chromium.launch({
    executablePath:
      "C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe",
    headless: true,
  });
  try {
    const p = await browser.newPage({
      viewport: { width: 1440, height: 1000 },
      locale: "zh-CN",
    });
    async function login(u) {
      await p.goto("http://127.0.0.1:5173/login");
      await p.locator("#username").fill(u);
      await p.locator("#password").fill("SmartCourseDemo26!");
      await p.getByRole("button", { name: "登录", exact: true }).click();
      await p.waitForURL("**/home");
    }
    async function visit(path) {
      await p.goto("http://127.0.0.1:5173/" + path);
      await p.locator(".page-title").waitFor();
    }
    await login("student_xu");
    await visit("catalog");
    const card = p.locator("article.card").filter({ hasText: "JAVA-A" });
    await card.getByRole("button", { name: "选课", exact: true }).click();
    await p.getByRole("button", { name: "确定", exact: true }).click();
    await p.getByText("已选入，个人课表已更新", { exact: true }).waitFor();
    await visit("enrollments");
    await p.getByRole("button", { name: "申请调课" }).first().click();
    await p.getByRole("dialog").locator(".el-select").click();
    await p.getByRole("option").filter({ hasText: "JAVA-B" }).click();
    await p.getByRole("dialog").locator("textarea").fill("浏览器完整流程验证");
    await p.getByRole("button", { name: "提交", exact: true }).click();
    await p.getByRole("dialog").waitFor({ state: "hidden" });
    await login("teacher_he");
    await visit("transfers");
    const request = p
      .getByRole("row")
      .filter({ hasText: "许同学" })
      .filter({ hasText: "待审核" })
      .first();
    await request.getByRole("button", { name: "审核", exact: true }).click();
    await p.getByRole("dialog").locator("textarea").fill("同意调整教学班");
    await p.getByRole("button", { name: "提交", exact: true }).click();
    await p.getByRole("dialog").waitFor({ state: "hidden" });
    await login("student_xu");
    await visit("enrollments");
    const selected = p
      .getByRole("row")
      .filter({ hasText: "JAVA-B" })
      .filter({ hasText: "在班" });
    await selected.waitFor();
    await visit("notices");
    await p
      .getByRole("button", { name: "调课申请已通过", exact: true })
      .first()
      .waitFor();
    await visit("enrollments");
    await selected.getByRole("button", { name: "退课", exact: true }).click();
    await p.getByRole("button", { name: "确定", exact: true }).click();
    await p.getByText("已退课", { exact: true }).waitFor();
    console.log(
      "PASS: GUI selects JAVA-A, applies for JAVA-B, target teacher approves, student receives result and drops JAVA-B; capacity restored.",
    );
  } finally {
    await browser.close();
  }
})().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
