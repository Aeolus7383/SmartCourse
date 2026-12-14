<script setup lang="ts">
import { onMounted, ref } from "vue";
import { ElMessage } from "element-plus";
import { get, post, type Category } from "./api";
import {
  useWorkspace,
  showError,
  confirmAction,
  days,
  weeksText,
  type Row,
} from "./workspace";
import { usePage } from "./usePage";
const ws = useWorkspace(),
  categories = ref<Category[]>([]);
const keyword = ref(""),
  search = ref(""),
  category = ref(""),
  detail = ref<Row>(),
  open = ref(false),
  saving = ref(false);
const { rows, total, page, size, loading, error, load } = usePage(
  () => "/student/sections",
  () => ({
    termId: ws.termId,
    keyword: search.value,
    categoryId: category.value || undefined,
  }),
  9,
);
onMounted(async () => {
  try {
    categories.value = await get<Category[]>("/categories");
  } catch (e) {
    showError(e);
  }
});
function submit() {
  search.value = keyword.value.trim();
  void load();
}
async function inspect(id: string) {
  try {
    detail.value = await get<Row>("/student/sections/" + id);
    open.value = true;
  } catch (e) {
    showError(e);
  }
}
async function select(row: Row) {
  if (
    saving.value ||
    !(await confirmAction(
      "确定选入 " + row.courseName + "（" + row.code + "）？",
    ))
  )
    return;
  saving.value = true;
  try {
    await post("/student/enrollments", { sectionId: row.id });
    ElMessage.success("已选入，个人课表已更新");
    open.value = false;
  } catch (e) {
    showError(e);
  } finally {
    saving.value = false;
    await load(page.value);
  }
}
</script>
<template>
  <form class="filters" @submit.prevent="submit">
    <el-input
      v-model="keyword"
      placeholder="搜索课程名称"
      clearable
      maxlength="100"
      @clear="submit"
    />
    <el-select
      v-model="category"
      placeholder="全部分类"
      aria-label="分类"
      @change="load()"
      ><el-option value="" label="全部分类" /><el-option
        v-for="c in categories"
        :key="c.id"
        :value="c.id"
        :label="c.name"
    /></el-select>
    <el-button type="primary" native-type="submit">查询课程</el-button>
  </form>
  <div v-if="error" class="state" role="alert">
    {{ error }} <el-button @click="load()">重试</el-button>
  </div>
  <div v-else v-loading="loading">
    <p class="count">共 {{ total }} 个教学班</p>
    <div v-if="rows.length" class="cards">
      <article v-for="s in rows" :key="s.id" class="card">
        <div class="card-head">
          <span class="code">{{ s.code }}</span
          ><span class="tag"
            >{{ s.kind === "REQUIRED" ? "必修" : "选修" }} ·
            {{ s.credits }} 学分</span
          >
        </div>
        <h2>{{ s.courseName }}</h2>
        <p class="meta">{{ s.teacherName }} · {{ s.categoryName }}</p>
        <div v-for="m in s.meetings" :key="m.id" class="meeting">
          周{{ days[m.weekday - 1] }} 第 {{ m.firstPeriod }}–{{
            m.lastPeriod
          }}
          节 · {{ m.room }}<small>{{ weeksText(m.weeks) }}</small>
        </div>
        <footer>
          <span>已选 {{ s.selectedCount }} / {{ s.capacity }}</span
          ><strong>剩余 {{ s.remaining }} 席</strong>
        </footer>
        <progress :value="s.selectedCount" :max="s.capacity" />
        <div class="actions">
          <el-button @click="inspect(s.id)">课程详情</el-button
          ><el-button
            type="primary"
            :disabled="!s.remaining || saving"
            @click="select(s)"
            >选课</el-button
          >
        </div>
      </article>
    </div>
    <el-empty v-else-if="!loading" description="没有符合条件的教学班" />
    <el-pagination
      v-if="total > size"
      layout="prev, pager, next"
      :total="total"
      :page-size="size"
      :current-page="page"
      @current-change="load"
    />
  </div>
  <el-dialog v-model="open" title="课程详情" width="min(510px,95vw)"
    ><template v-if="detail"
      ><span class="code">{{ detail.code }}</span>
      <h2>{{ detail.courseName }}</h2>
      <p>{{ detail.description }}</p>
      <p>
        {{ detail.teacherName }} · {{ detail.categoryName }} ·
        {{ detail.credits }} 学分
      </p>
      <p v-for="m in detail.meetings" :key="m.id">
        周{{ days[m.weekday - 1] }} 第 {{ m.firstPeriod }}–{{ m.lastPeriod }} 节
        · {{ m.room }} · {{ weeksText(m.weeks) }}
      </p>
      <el-button
        type="primary"
        :disabled="!detail.remaining || saving"
        @click="select(detail)"
        >选入此班</el-button
      ></template
    ></el-dialog
  >
</template>
