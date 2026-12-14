<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { ElMessage } from "element-plus";
import { get, http, post } from "../api";
import { usePage } from "../usePage";
import { fields, type Field } from "../adminFields";
import {
  confirmAction,
  showError,
  useWorkspace,
  days,
  type Row,
} from "../workspace";
const props = defineProps<{ resource: string }>(),
  ws = useWorkspace();
const columns = fields[props.resource],
  base = "/admin/" + props.resource;
const visible = computed(() =>
  columns.filter((f) => !["password", "body", "description"].includes(f.key)),
);
const choices = ref<Record<string, Row[]>>({}),
  keyword = ref(""),
  search = ref(""),
  form = ref<Row>({}),
  opened = ref(false),
  saving = ref(false);
const { rows, total, page, size, error, loading, load } = usePage(
  () => base,
  () => ({ keyword: search.value }),
  12,
);
async function options() {
  try {
    for (const f of columns.filter((f) => f.source))
      choices.value[f.key] = await get<Row[]>("/admin/options/" + f.source);
  } catch (e) {
    showError(e);
  }
}
onMounted(options);
function display(row: Row, f: Field) {
  const v = row[f.key];
  if (f.type === "reference")
    return choices.value[f.key]?.find((o) => o.id === v)?.name ?? v;
  if (f.type === "select") return f.options?.find((o) => o[0] === v)?.[1];
  if (f.type === "boolean") return v ? "是" : "否";
  if (f.type === "datetime") return String(v).slice(0, 16).replace("T", " ");
  return v;
}
function slot() {
  return {
    weekday: 1,
    firstPeriod: 1,
    lastPeriod: 2,
    room: "",
    weekText: "1-16",
  };
}
async function edit(id?: string) {
  try {
    const initial: Row = id ? await get<Row>(base + "/" + id) : {};
    const d: Row = { id };
    for (const f of columns) {
      const v = initial[f.key];
      if (f.type === "boolean") d[f.key] = v == null ? true : !!v;
      else if (f.type === "datetime")
        d[f.key] = v ? String(v).slice(0, 16) : "";
      else if (f.type === "number")
        d[f.key] = v ?? (f.key === "weekCount" ? 16 : 1);
      else
        d[f.key] =
          v ??
          (f.type === "select"
            ? f.options?.[0][0]
            : f.key === "termId"
              ? ws.termId
              : "");
    }
    if (props.resource === "sections")
      d.meetings = id
        ? initial.meetings.map((m: Row) => ({
            ...m,
            weekText: m.weeks.join(","),
          }))
        : [slot()];
    form.value = d;
    opened.value = true;
  } catch (e) {
    showError(e);
  }
}
function parseWeeks(value: string) {
  const weeks = new Set<number>();
  for (const part of value.split(/[,，、]/)) {
    const m = /^\s*(\d+)(?:\s*-\s*(\d+))?\s*$/.exec(part);
    if (!m) throw Error("教学周示例：1-4,6,8");
    const a = Number(m[1]),
      b = Number(m[2] ?? m[1]);
    if (a < 1 || a > b || b > 53) throw Error("教学周须在 1–53 周之间");
    for (let n = a; n <= b; n++) weeks.add(n);
  }
  return [...weeks].sort((a, b) => a - b);
}
async function save() {
  if (saving.value) return;
  const d = form.value,
    payload: Row = {};
  try {
    for (const f of columns) {
      let v = d[f.key];
      if (f.key === "password" && d.id && !v) continue;
      if (v === undefined || v === null || (typeof v === "string" && !v.trim()))
        throw Error("请填写" + f.label);
      if (f.type === "datetime") v = v + ":00+08:00";
      payload[f.key] = v;
    }
    if (props.resource === "sections")
      payload.meetings = d.meetings.map((m: Row) => ({
        weekday: m.weekday,
        firstPeriod: m.firstPeriod,
        lastPeriod: m.lastPeriod,
        room: m.room,
        weeks: parseWeeks(m.weekText),
      }));
  } catch (e) {
    ElMessage.warning((e as Error).message);
    return;
  }
  saving.value = true;
  try {
    if (d.id) await http.put(base + "/" + d.id, payload);
    else await post(base, payload);
    opened.value = false;
    ElMessage.success("保存成功");
    await load(page.value);
    if (props.resource === "terms") await ws.refreshTerms();
  } catch (e) {
    showError(e);
  } finally {
    saving.value = false;
  }
}
async function remove(row: Row) {
  if (
    !(await confirmAction(
      "确定删除“" +
        (row.name || row.displayName || row.title || row.code) +
        "”？",
    ))
  )
    return;
  try {
    await http.delete(base + "/" + row.id);
    ElMessage.success("已删除");
    await load(page.value);
    if (props.resource === "terms") await ws.refreshTerms();
  } catch (e) {
    showError(e);
  }
}
</script>
<template>
  <section class="panel">
    <form
      class="toolrow"
      @submit.prevent="
        search = keyword.trim();
        load();
      "
    >
      <el-input
        v-model="keyword"
        placeholder="输入名称或编码"
        clearable
        @clear="
          search = '';
          load();
        "
      />
      <el-button native-type="submit">查询</el-button
      ><el-button type="primary" @click="edit()">新增</el-button
      ><span class="muted">共 {{ total }} 条</span>
    </form>
    <div v-if="error" class="state">
      {{ error }} <el-button @click="load()">重试</el-button>
    </div>
    <el-table
      v-else
      :data="rows"
      v-loading="loading"
      empty-text="暂无记录"
      stripe
      ><el-table-column
        v-for="f in visible"
        :key="f.key"
        :label="f.label"
        :min-width="f.type === 'datetime' ? 160 : 100"
        show-overflow-tooltip
      >
        <template #default="{ row }">{{
          display(row, f)
        }}</template></el-table-column
      >
      <el-table-column label="操作" fixed="right" width="106"
        ><template #default="{ row }"
          ><el-button link type="primary" @click="edit(row.id)">编辑</el-button
          ><el-button link type="danger" @click="remove(row)"
            >删除</el-button
          ></template
        ></el-table-column
      ></el-table
    >
    <el-pagination
      v-if="total > size"
      :total="total"
      :page-size="size"
      :current-page="page"
      layout="prev,pager,next"
      @current-change="load"
    />
  </section>
  <el-dialog
    v-model="opened"
    :title="form.id ? '编辑记录' : '新增记录'"
    width="min(660px,96vw)"
    destroy-on-close
    ><form @submit.prevent="save">
      <div class="form-grid">
        <div
          v-for="f in columns"
          :key="f.key"
          :class="{ wide: f.type === 'text' }"
        >
          <label :for="'field-' + f.key">{{ f.label }}</label>
          <el-switch
            v-if="f.type === 'boolean'"
            :id="'field-' + f.key"
            v-model="form[f.key]"
          />
          <el-select
            v-else-if="f.type === 'reference'"
            v-model="form[f.key]"
            :id="'field-' + f.key"
            filterable
            ><el-option
              v-for="o in choices[f.key]"
              :key="o.id"
              :value="o.id"
              :label="o.name"
          /></el-select>
          <el-select
            v-else-if="f.type === 'select'"
            v-model="form[f.key]"
            :id="'field-' + f.key"
            ><el-option
              v-for="o in f.options"
              :key="o[0]"
              :value="o[0]"
              :label="o[1]"
          /></el-select>
          <el-input-number
            v-else-if="f.type === 'number'"
            :id="'field-' + f.key"
            v-model="form[f.key]"
            :min="f.key === 'credits' ? 0.1 : 1"
            :step="f.key === 'credits' ? 0.1 : 1"
            :max="f.max"
          />
          <el-input
            v-else
            v-model="form[f.key]"
            :id="'field-' + f.key"
            :maxlength="f.max"
            :type="
              f.type === 'text'
                ? 'textarea'
                : f.type === 'datetime'
                  ? 'datetime-local'
                  : f.type === 'date'
                    ? 'date'
                    : f.type === 'password'
                      ? 'password'
                      : 'text'
            "
            :placeholder="
              f.type === 'password' && form.id ? '留空保留原密码' : ''
            "
          />
        </div>
      </div>
      <template v-if="resource === 'sections'"
        ><header class="panel-head">
          <h3>上课时段</h3>
          <el-button @click="form.meetings.push(slot())">添加时段</el-button>
        </header>
        <div class="slot-editor" v-for="(m, i) in form.meetings" :key="i">
          <div class="form-grid">
            <label
              >星期<el-select v-model="m.weekday"
                ><el-option
                  v-for="(d, j) in days"
                  :key="d"
                  :label="'周' + d"
                  :value="j + 1" /></el-select
            ></label>
            <label>教室<el-input v-model="m.room" /></label
            ><label
              >开始节次<el-input-number
                v-model="m.firstPeriod"
                :min="1"
                :max="255" /></label
            ><label
              >结束节次<el-input-number
                v-model="m.lastPeriod"
                :min="m.firstPeriod"
                :max="255"
            /></label>
            <label class="wide"
              >教学周（如 1-4,6,8）<el-input v-model="m.weekText"
            /></label>
          </div>
          <el-button link type="danger" @click="form.meetings.splice(i, 1)"
            >移除此时段</el-button
          >
        </div></template
      >
      <div class="actions">
        <el-button @click="opened = false">取消</el-button
        ><el-button native-type="submit" type="primary" :loading="saving"
          >保存</el-button
        >
      </div>
    </form></el-dialog
  >
</template>
