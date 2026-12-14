<script setup lang="ts">
import { computed, defineAsyncComponent, onMounted, ref } from "vue";
import { get, errorText } from "../api";
import { useWorkspace, dateText, statusNames, type Row } from "../workspace";
const Chart = defineAsyncComponent(() => import("./Chart.vue"));
const ws = useWorkspace(),
  data = ref<Row>(),
  teach = ref<Row[]>([]),
  error = ref(""),
  busy = ref(false);
async function read() {
  busy.value = true;
  error.value = "";
  try {
    data.value = await get<Row>(
      "/" + ws.role + (ws.role === "admin" ? "/statistics" : "/overview"),
      { termId: ws.termId },
    );
    if (ws.role === "teacher")
      teach.value = await get<Row[]>("/teacher/statistics", {
        termId: ws.termId,
      });
  } catch (e) {
    error.value = errorText(e);
  } finally {
    busy.value = false;
  }
}
onMounted(read);
const metrics = computed(() => {
  const d = data.value;
  if (!d) return [];
  if (ws.role === "admin")
    return [
      ["学生人数", d.studentCount],
      ["教师人数", d.teacherCount],
      ["本学期开课数", d.courseCount],
      ["教学班", d.sectionUtilization.length],
    ];
  if (ws.role === "teacher")
    return [
      ["授课教学班", d.sectionCount],
      ["选课人次", d.selectedCount],
      ["待审调课", d.pendingTransferCount],
    ];
  return [
    ["当前课程", d.selectedCourseCount],
    ["已选总学分", d.credits.total],
    ["必修学分", d.credits.required],
    ["选修学分", d.credits.elective],
    ["待审调课", d.pendingTransferCount],
  ];
});
function values(rows: Row[], k: string) {
  return rows.map((r) => Number(r[k]));
}
function labels(rows: Row[], k: string) {
  return rows.map((r) => statusNames[r[k]] || String(r[k]));
}
</script>
<template>
  <div v-loading="busy">
    <div v-if="error" class="state">
      {{ error }} <el-button @click="read">重试</el-button>
    </div>
    <template v-else-if="data"
      ><div class="metrics">
        <article v-for="[label, value] in metrics" :key="label">
          <small>{{ label }}</small
          ><strong>{{ value }}</strong>
        </article>
      </div>
      <div v-if="ws.role === 'admin'" class="chart-grid">
        <Chart
          title="教务规模"
          :labels="['学生', '教师', '开课课程']"
          :values="[data.studentCount, data.teacherCount, data.courseCount]"
        />
        <Chart
          title="热门课程 · 选课人次"
          :labels="labels(data.popularCourses, 'name')"
          :values="values(data.popularCourses, 'count')"
        />
        <Chart
          title="教学班容量使用率"
          unit="%"
          :labels="labels(data.sectionUtilization, 'code')"
          :values="
            data.sectionUtilization.map((s: Row) =>
              Math.round(s.utilization * 100),
            )
          "
        />
        <Chart
          title="每日选入学生人数"
          kind="line"
          :labels="labels(data.selectionTrend, 'date')"
          :values="values(data.selectionTrend, 'count')"
        />
        <Chart
          title="课程类型分布"
          kind="pie"
          :labels="labels(data.courseKinds, 'kind')"
          :values="values(data.courseKinds, 'count')"
        />
        <Chart
          title="调课申请状态"
          kind="pie"
          :labels="labels(data.transferStates, 'status')"
          :values="values(data.transferStates, 'count')"
        />
      </div>
      <template v-else
        ><div class="quick">
          <router-link :to="ws.role === 'student' ? '/catalog' : '/teaching'"
            ><strong>{{
              ws.role === "student" ? "浏览课程大厅" : "查看授课课程"
            }}</strong
            ><span>→</span></router-link
          >
          <router-link to="/timetable"
            ><strong>本学期课表</strong><span>→</span></router-link
          ><router-link to="/transfers"
            ><strong>调课进度</strong><span>→</span></router-link
          >
        </div>
        <Chart
          v-if="ws.role === 'teacher'"
          title="授课班容量使用率"
          unit="%"
          :labels="labels(teach, 'code')"
          :values="teach.map((s) => Math.round(s.utilization * 100))"
        />
        <section class="panel">
          <header class="panel-head">
            <h2>近期通知</h2>
            <router-link to="/notices">查看全部 →</router-link>
          </header>
          <article class="feed" v-for="n in data.latestNotices" :key="n.id">
            <span class="tag">{{ statusNames[n.audience] }}</span
            ><strong>{{ n.title }}</strong
            ><time>{{ dateText(n.publishedAt) }}</time>
          </article>
          <el-empty v-if="!data.latestNotices.length" description="暂无通知" />
        </section> </template
    ></template>
  </div>
</template>
