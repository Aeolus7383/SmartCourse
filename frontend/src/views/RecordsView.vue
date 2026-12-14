<script setup lang="ts">
import { computed, ref, onMounted } from "vue";
import { ElMessage } from "element-plus";
import { get, post, http, type Page } from "../api";
import {
  confirmAction,
  dateText,
  showError,
  statusNames,
  useWorkspace,
  type Row,
} from "../workspace";
import { allPages, usePage } from "../usePage";

const props = defineProps<{ view: string }>();
const ws = useWorkspace(),
  role = "/" + ws.role;
const isStudent = ws.role === "student",
  isAdmin = ws.role === "admin";
const filter = ref(props.view === "enrollments" && isStudent ? "ACTIVE" : ""),
  studentId = ref(""),
  sectionId = ref("");
const people = ref<Row[]>([]),
  classes = ref<Row[]>([]);
const path = computed(() =>
  props.view === "notices"
    ? "/notices"
    : role + "/" + (props.view === "teaching" ? "sections" : props.view),
);
const { rows, page, total, size, load, loading, error } = usePage(
  () => path.value,
  () => ({
    termId: ws.termId,
    scope: props.view === "enrollments" ? filter.value || "ALL" : undefined,
    status: props.view === "transfers" ? filter.value || undefined : undefined,
    audience: props.view === "notices" ? filter.value : undefined,
    studentId: studentId.value || undefined,
    sectionId:
      props.view === "enrollments" ? sectionId.value || undefined : undefined,
    targetSectionId:
      props.view === "transfers" ? sectionId.value || undefined : undefined,
  }),
);
onMounted(async () => {
  if (isAdmin)
    try {
      [people.value, classes.value] = await Promise.all([
        get<Row[]>("/admin/options/students"),
        get<Row[]>("/admin/options/sections"),
      ]);
    } catch (e) {
      showError(e);
    }
});
const mode = ref(""),
  record = ref<Row>({}),
  targets = ref<Row[]>([]),
  target = ref(""),
  note = ref(""),
  title = ref("");
const action = ref("APPROVE"),
  busy = ref(false),
  modal = ref(false),
  roster = ref<Row[]>([]),
  rosterPage = ref(1),
  rosterTotal = ref(0),
  rosterSearch = ref("");
const captions: Record<string, string> = {
  apply: "提交调课申请",
  decision: "处理调课申请",
  detail: "调课详情",
  publish: "发布课程通知",
  roster: "选课学生名单",
  notice: "通知详情",
};
async function show(kind: string, row: Row) {
  try {
    record.value = row;
    note.value = "";
    title.value = "";
    target.value = "";
    action.value = "APPROVE";
    mode.value = kind;
    if (kind === "apply") {
      targets.value = (
        await allPages("/student/sections", {
          termId: ws.termId,
          courseId: row.section.courseId,
        })
      ).filter((s) => s.id !== row.section.id);
    }
    if (kind === "notice") record.value = await get<Row>("/notices/" + row.id);
    if (kind === "detail" || kind === "decision")
      record.value = await get<Row>(role + "/transfers/" + row.id);
    if (kind === "roster") {
      rosterSearch.value = "";
      await readRoster();
    }
    modal.value = true;
  } catch (e) {
    showError(e);
  }
}
async function readRoster(p = 1) {
  try {
    const r = await get<Page<Row>>(
      "/teacher/sections/" + record.value.id + "/students",
      { page: p, size: 10, keyword: rosterSearch.value },
    );
    roster.value = r.items;
    rosterTotal.value = r.total;
    rosterPage.value = p;
  } catch (e) {
    showError(e);
  }
}
async function change(kind: string, row: Row) {
  if (
    busy.value ||
    !(await confirmAction(
      kind === "drop"
        ? "退课后将释放该班名额，确定继续？"
        : "确定撤回本次调课申请？",
    ))
  )
    return;
  busy.value = true;
  try {
    if (kind === "drop") await http.delete("/student/enrollments/" + row.id);
    else await post("/student/transfers/" + row.id + "/withdraw");
    ElMessage.success(kind === "drop" ? "已退课" : "申请已撤回");
    await load(page.value);
  } catch (e) {
    showError(e);
  } finally {
    busy.value = false;
  }
}
async function save() {
  if (busy.value) return;
  const id = record.value.id;
  if (mode.value === "apply" && (!target.value || !note.value.trim())) {
    ElMessage.warning("请选择目标教学班并填写申请理由");
    return;
  }
  if (mode.value === "publish" && (!title.value.trim() || !note.value.trim())) {
    ElMessage.warning("请填写标题和正文");
    return;
  }
  if (
    mode.value === "decision" &&
    (isAdmin || action.value === "REJECT") &&
    !note.value.trim()
  ) {
    ElMessage.warning("请填写处理理由");
    return;
  }
  busy.value = true;
  try {
    if (mode.value === "apply")
      await post("/student/transfers", {
        sourceEnrollmentId: id,
        targetSectionId: target.value,
        reason: note.value,
      });
    if (mode.value === "decision")
      await post(role + "/transfers/" + id + "/decision", {
        decision: action.value,
        opinion: note.value,
      });
    if (mode.value === "publish")
      await post("/teacher/sections/" + id + "/notices", {
        title: title.value,
        body: note.value,
      });
    modal.value = false;
    ElMessage.success("已保存");
    await load(page.value);
  } catch (e) {
    showError(e);
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <section class="panel">
    <div class="toolrow">
      <el-select
        v-if="view === 'enrollments'"
        v-model="filter"
        placeholder="所有记录"
        @change="load()"
        ><el-option label="所有记录" value="ALL" /><el-option
          label="当前有效"
          value="ACTIVE"
      /></el-select>
      <el-select
        v-if="view === 'transfers'"
        v-model="filter"
        placeholder="全部审核状态"
        @change="load()"
        ><el-option label="全部状态" value="" /><el-option
          v-for="s in ['PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN']"
          :key="s"
          :label="statusNames[s]"
          :value="s"
      /></el-select>
      <el-select
        v-if="view === 'notices'"
        v-model="filter"
        placeholder="全部消息"
        @change="load()"
        ><el-option label="全部消息" value="" /><el-option
          v-for="s in ['SYSTEM', 'SECTION', 'PERSONAL']"
          :key="s"
          :label="statusNames[s]"
          :value="s"
      /></el-select>
      <template v-if="isAdmin"
        ><el-select
          v-model="studentId"
          filterable
          clearable
          placeholder="筛选学生"
          @change="load()"
          ><el-option
            v-for="p in people"
            :key="p.id"
            :label="p.name"
            :value="p.id"
        /></el-select>
        <el-select
          v-model="sectionId"
          filterable
          clearable
          placeholder="筛选教学班"
          @change="load()"
          ><el-option
            v-for="s in classes"
            :key="s.id"
            :label="s.name"
            :value="s.id" /></el-select
      ></template>
      <span class="muted">共 {{ total }} 条</span>
      <router-link v-if="view === 'transfers' && isStudent" to="/enrollments"
        >从已选课程申请调课 →</router-link
      >
    </div>
    <div v-if="error" class="state" role="alert">
      {{ error }} <el-button @click="load(page)">重试</el-button>
    </div>
    <el-table
      v-else
      :data="rows"
      v-loading="loading"
      empty-text="暂无记录"
      stripe
    >
      <template v-if="view === 'enrollments'"
        ><el-table-column v-if="isAdmin" prop="studentName" label="学生" />
        <el-table-column
          prop="section.courseName"
          label="课程"
          min-width="130"
        /><el-table-column prop="section.code" label="教学班" />
        <el-table-column label="选入方式"
          ><template #default="{ row }">{{
            statusNames[row.entryKind]
          }}</template></el-table-column
        >
        <el-table-column label="选入时间" min-width="148"
          ><template #default="{ row }">{{
            dateText(row.createdAt)
          }}</template></el-table-column
        >
        <el-table-column label="状态"
          ><template #default="{ row }"
            ><el-tag :type="row.endedAt ? 'info' : 'success'">{{
              row.endedAt
                ? row.exitKind === "DROP"
                  ? "已退课"
                  : "已换出"
                : "在班"
            }}</el-tag></template
          ></el-table-column
        >
        <el-table-column v-if="isStudent" label="操作" min-width="140"
          ><template #default="{ row }"
            ><template v-if="!row.endedAt">
              <el-button link type="primary" @click="show('apply', row)"
                >申请调课</el-button
              ><el-button link type="danger" @click="change('drop', row)"
                >退课</el-button
              ></template
            ></template
          ></el-table-column
        ></template
      >
      <template v-if="view === 'transfers'"
        ><el-table-column prop="studentName" label="申请人" /><el-table-column
          prop="sourceSection.courseName"
          label="课程"
          min-width="130"
        />
        <el-table-column label="调班方向" min-width="170"
          ><template #default="{ row }"
            >{{ row.sourceSection.code }} →
            {{ row.targetSection.code }}</template
          ></el-table-column
        >
        <el-table-column label="状态"
          ><template #default="{ row }"
            ><el-tag
              :type="
                (
                  {
                    PENDING: 'warning',
                    APPROVED: 'success',
                    REJECTED: 'danger',
                  } as Record<string, any>
                )[row.status] || 'info'
              "
              >{{ statusNames[row.status] }}</el-tag
            ></template
          ></el-table-column
        >
        <el-table-column label="申请时间" min-width="148"
          ><template #default="{ row }">{{
            dateText(row.createdAt)
          }}</template></el-table-column
        >
        <el-table-column label="操作" min-width="110"
          ><template #default="{ row }"
            ><el-button link @click="show('detail', row)">详情</el-button
            ><el-button
              v-if="row.status === 'PENDING'"
              link
              type="primary"
              @click="
                isStudent ? change('withdraw', row) : show('decision', row)
              "
              >{{ isStudent ? "撤回" : "审核" }}</el-button
            ></template
          ></el-table-column
        ></template
      >
      <template v-if="view === 'teaching'"
        ><el-table-column prop="courseName" label="授课课程" /><el-table-column
          prop="code"
          label="教学班"
        /><el-table-column label="名额"
          ><template #default="{ row }"
            >{{ row.selectedCount }} / {{ row.capacity }}</template
          ></el-table-column
        >
        <el-table-column label="使用率"
          ><template #default="{ row }"
            >{{ Math.round(row.utilization * 100) }}%</template
          ></el-table-column
        ><el-table-column label="操作" min-width="165"
          ><template #default="{ row }"
            ><el-button link type="primary" @click="show('roster', row)"
              >学生名单</el-button
            ><el-button link @click="show('publish', row)"
              >发布通知</el-button
            ></template
          ></el-table-column
        ></template
      >
      <template v-if="view === 'notices'"
        ><el-table-column label="消息标题" min-width="180"
          ><template #default="{ row }"
            ><el-button link type="primary" @click="show('notice', row)">{{
              row.title
            }}</el-button></template
          ></el-table-column
        >
        <el-table-column label="类型"
          ><template #default="{ row }">{{
            statusNames[row.audience]
          }}</template></el-table-column
        ><el-table-column prop="authorName" label="发布人" /><el-table-column
          label="时间"
          ><template #default="{ row }">{{
            dateText(row.publishedAt)
          }}</template></el-table-column
        ></template
      > </el-table
    ><el-pagination
      v-if="total > size"
      layout="prev, pager, next"
      :total="total"
      :current-page="page"
      :page-size="size"
      @current-change="load"
    />
  </section>
  <el-dialog
    v-model="modal"
    :title="captions[mode]"
    width="min(580px,95vw)"
    destroy-on-close
  >
    <template v-if="mode === 'apply'"
      ><p>
        当前教学班：{{ record.section?.courseName }} ·
        {{ record.section?.code }}
      </p>
      <label>目标教学班</label>
      <el-select v-model="target" placeholder="选择同课程的其他班"
        ><el-option
          v-for="s in targets"
          :key="s.id"
          :value="s.id"
          :label="
            s.code + ' · ' + s.teacherName + ' · 余 ' + s.remaining + ' 席'
          "
      /></el-select>
      <p v-if="!targets.length">当前没有其他开放的教学班。</p></template
    >
    <template v-if="mode === 'detail' || mode === 'decision'"
      ><h3>{{ record.sourceSection?.courseName }}</h3>
      <p>
        {{ record.sourceSection?.code }} → {{ record.targetSection?.code }} ·
        {{ record.studentName }}
      </p>
      <p class="note">{{ record.reason }}</p>
      <p>
        审核状态：{{ statusNames[record.status] }} ·
        {{ dateText(record.createdAt) }}
      </p>
      <p v-if="record.handledAt">
        处理人：{{ record.handlerName }} · {{ dateText(record.handledAt)
        }}<br />{{ record.opinion }}
      </p>
      <el-radio-group v-if="mode === 'decision'" v-model="action"
        ><el-radio-button value="APPROVE">通过</el-radio-button
        ><el-radio-button value="REJECT">驳回</el-radio-button></el-radio-group
      ></template
    >
    <template v-if="mode === 'publish'"
      ><p>{{ record.courseName }} · {{ record.code }}</p>
      <label>通知标题</label><el-input v-model="title" maxlength="120"
    /></template>
    <template v-if="['publish', 'apply', 'decision'].includes(mode)"
      ><label>{{
        mode === "publish"
          ? "通知正文"
          : mode === "apply"
            ? "申请理由"
            : "处理意见"
      }}</label>
      <el-input
        type="textarea"
        v-model="note"
        :rows="4"
        :maxlength="mode === 'publish' ? 8000 : 500"
        show-word-limit
    /></template>
    <template v-if="mode === 'notice'"
      ><h3>{{ record.title }}</h3>
      <p class="muted">
        {{ record.authorName }} · {{ dateText(record.publishedAt) }}
      </p>
      <p class="note">{{ record.body }}</p></template
    >
    <template v-if="mode === 'roster'"
      ><h3>{{ record.courseName }} · {{ record.code }}</h3>
      <el-input
        v-model="rosterSearch"
        placeholder="按学号或姓名，回车搜索"
        @keyup.enter="readRoster()" />
      <el-table :data="roster" empty-text="暂无选课学生"
        ><el-table-column prop="studentNo" label="学号" /><el-table-column
          prop="displayName"
          label="姓名" /><el-table-column prop="className" label="班级"
      /></el-table>
      <el-pagination
        v-if="rosterTotal > 10"
        :page-size="10"
        :current-page="rosterPage"
        :total="rosterTotal"
        layout="prev,pager,next"
        @current-change="readRoster"
    /></template>
    <template #footer
      ><el-button @click="modal = false">关闭</el-button
      ><el-button
        v-if="['publish', 'apply', 'decision'].includes(mode)"
        type="primary"
        :loading="busy"
        @click="save"
        >提交</el-button
      ></template
    >
  </el-dialog>
</template>
