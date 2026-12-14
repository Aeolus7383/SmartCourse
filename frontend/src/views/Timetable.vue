<script setup lang="ts">
import { computed, ref, watch } from "vue";
import { get, errorText } from "../api";
import { useWorkspace, days, type Row } from "../workspace";
const ws = useWorkspace(),
  items = ref<Row[]>([]),
  error = ref(""),
  busy = ref(false);
const last = computed(() =>
  Math.max(10, ...items.value.map((s) => Number(s.meeting.lastPeriod))),
);
async function read() {
  const week = ws.week;
  busy.value = true;
  error.value = "";
  try {
    const data = await get<Row[]>("/" + ws.role + "/timetable", {
      termId: ws.termId,
      week,
    });
    if (ws.week === week) items.value = data;
  } catch (e) {
    if (ws.week === week) error.value = errorText(e);
  } finally {
    if (ws.week === week) busy.value = false;
  }
}
watch(() => ws.week, read, { immediate: true });
</script>
<template>
  <section class="panel">
    <div class="toolrow">
      <el-button :disabled="ws.week <= 1" @click="ws.week--">上一周</el-button>
      <el-select v-model="ws.week" aria-label="教学周"
        ><el-option
          v-for="w in ws.term?.weekCount"
          :key="w"
          :value="w"
          :label="'第 ' + w + ' 教学周'"
      /></el-select>
      <el-button
        :disabled="ws.week >= (ws.term?.weekCount ?? 1)"
        @click="ws.week++"
        >下一周</el-button
      ><span class="muted">{{ items.length }} 个上课时段</span>
    </div>
    <div v-if="error" role="alert">
      {{ error }} <el-button @click="read">重试</el-button>
    </div>
    <div v-else v-loading="busy" class="schedule-scroll">
      <div
        class="weekgrid"
        :style="{ gridTemplateRows: '42px repeat(' + last + ', 60px)' }"
      >
        <b>节次</b><b v-for="day in days" :key="day">周{{ day }}</b>
        <span
          v-for="n in last"
          :key="n"
          class="period"
          :style="{ gridColumn: 1, gridRow: n + 1 }"
          >{{ String(n).padStart(2, "0") }}</span
        >
        <div
          v-for="item in items"
          :key="item.meeting.id"
          class="lesson"
          :style="{
            gridColumn: item.meeting.weekday + 1,
            gridRow:
              item.meeting.firstPeriod +
              1 +
              ' / span ' +
              (item.meeting.lastPeriod - item.meeting.firstPeriod + 1),
            '--hue': (Number(item.sectionId) * 51 + 100) % 360,
          }"
        >
          <strong>{{ item.courseName }}</strong><small
            >{{ item.teacherName }} · {{ item.meeting.room }}</small
          ><small
            >第 {{ item.meeting.firstPeriod }}–{{
              item.meeting.lastPeriod
            }}
            节</small
          >
        </div>
      </div>
    </div>
    <p v-if="!busy && !error && !items.length" class="muted">
      本周暂无课程安排。
    </p>
  </section>
</template>
