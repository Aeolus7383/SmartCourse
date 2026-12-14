import { computed, ref } from "vue";
import { defineStore } from "pinia";
import { ElMessage, ElMessageBox } from "element-plus";
import { get, errorText, type Term } from "./api";
import { useSession } from "./session";

/** Administrative forms and tabular API projections use their server field names. */
export type Row = Record<string, any>;
export const useWorkspace = defineStore("workspace", () => {
  const terms = ref<Term[]>([]);
  const termId = ref("");
  const week = ref(1);
  const session = useSession();
  const role = computed(() => session.user?.role.toLowerCase() ?? "");
  const term = computed(() => terms.value.find((t) => t.id === termId.value));
  async function refreshTerms() {
    terms.value = await get<Term[]>("/terms");
    if (!terms.value.some((t) => t.id === termId.value)) {
      const date = new Intl.DateTimeFormat("sv-SE", {
        timeZone: "Asia/Shanghai",
      }).format(new Date());
      const started = terms.value.filter((t) => t.weekOneMonday <= date);
      const current = started.find(
        (t) =>
          Date.parse(t.weekOneMonday) + t.weekCount * 604800000 >
          Date.parse(date),
      );
      termId.value = (current ?? started[0] ?? terms.value.at(-1))?.id ?? "";
    }
    updateWeek();
  }
  function updateWeek() {
    if (term.value) {
      const today = new Intl.DateTimeFormat("sv-SE", {
        timeZone: "Asia/Shanghai",
      }).format(new Date());
      week.value = Math.max(
        1,
        Math.min(
          term.value.weekCount,
          1 +
            Math.floor(
              (Date.parse(today) - Date.parse(term.value.weekOneMonday)) /
                604800000,
            ),
        ),
      );
    }
  }
  return { terms, termId, term, week, role, refreshTerms, updateWeek };
});
export function showError(e: unknown) {
  ElMessage.error(errorText(e));
}
export async function confirmAction(message: string) {
  try {
    await ElMessageBox.confirm(message, "操作确认", {
      confirmButtonText: "确定",
      cancelButtonText: "取消",
      type: "warning",
    });
    return true;
  } catch {
    return false;
  }
}
export const statusNames: Record<string, string> = {
  PENDING: "待审核",
  APPROVED: "已通过",
  REJECTED: "已驳回",
  WITHDRAWN: "已撤回",
  SELECT: "在线选课",
  TRANSFER: "调课",
  DROP: "退课",
  OPEN: "已开放",
  DRAFT: "草稿",
  CLOSED: "已关闭",
  REQUIRED: "必修",
  ELECTIVE: "选修",
  PERSONAL: "个人通知",
  SYSTEM: "系统公告",
  SECTION: "课程通知",
};
export const days = ["一", "二", "三", "四", "五", "六", "日"];
export function weeksText(weeks: number[]) {
  if (weeks.length > 2) {
    const step = weeks[1] - weeks[0];
    if (
      [1, 2].includes(step) &&
      weeks.every((w, i) => w === weeks[0] + i * step)
    )
      return `${weeks[0]}–${weeks.at(-1)} 周${step === 2 ? (weeks[0] % 2 ? "（单周）" : "（双周）") : ""}`;
  }
  return weeks.join("、") + " 周";
}
export function dateText(value?: string | null) {
  return value ? value.slice(0, 16).replace("T", " ") : "—";
}
