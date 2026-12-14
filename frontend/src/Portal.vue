<script setup lang="ts">
import { computed, onMounted, ref, watch } from "vue";
import { useRoute, useRouter } from "vue-router";
import { useSession } from "./session";
import { navigation } from "./navigation";
import { useWorkspace, showError } from "./workspace";
import { errorText } from "./api";
import Catalog from "./Catalog.vue";
import Home from "./views/Home.vue";
import RecordsView from "./views/RecordsView.vue";
import Timetable from "./views/Timetable.vue";
import Admin from "./views/Admin.vue";

const session = useSession(),
  ws = useWorkspace(),
  router = useRouter(),
  route = useRoute();
const folded = ref(false),
  mobileOpen = ref(false),
  loading = ref(true),
  error = ref("");
const key = computed(() => route.path.slice(1) || "home");
const links = computed(() => navigation[ws.role] ?? []);
const title = computed(
  () => links.value.find(([k]) => k === key.value)?.[1] ?? "工作台",
);
const roleName = computed(
  () => ({ student: "学生", teacher: "教师", admin: "管理员" })[ws.role],
);
async function init() {
  loading.value = true;
  error.value = "";
  try {
    await ws.refreshTerms();
  } catch (e) {
    error.value = errorText(e);
  } finally {
    loading.value = false;
  }
}
async function userMenu(action: string) {
  if (action === "profile") await router.push("/profile");
  else
    try {
      await session.logout();
      await router.replace("/login");
    } catch (e) {
      showError(e);
    }
}
watch(key, () => {
  mobileOpen.value = false;
});
onMounted(init);
</script>
<template>
  <div class="portal" :class="{ folded }">
    <button
      v-if="mobileOpen"
      class="scrim"
      aria-label="收起导航"
      @click="mobileOpen = false"
    ></button>
    <aside class="rail" :class="{ open: mobileOpen }">
      <div class="brand"><span class="mark">S</span><b>SmartCourse</b></div>
      <nav aria-label="主导航">
        <router-link
          v-for="([path, label], i) in links"
          :key="path"
          :to="'/' + path"
          :class="{ active: key === path }"
          :title="label"
        >
          <span class="nav-icon" aria-hidden="true">{{
            ["◫", "▤", "▦", "◷", "⇄", "◇", "◎"][i % 7]
          }}</span><span class="nav-name">{{ label }}</span></router-link
        >
      </nav>
    </aside>
    <div class="stage">
      <header class="bar">
        <div>
          <button
            class="nav-toggle"
            aria-label="展开或收起导航"
            @click="
              folded = !folded;
              mobileOpen = !mobileOpen;
            "
          >
            ☰
          </button>
          <span class="breadcrumb"
            >{{ roleName }}端 <span>/</span> {{ title }}</span
          >
        </div>
        <el-dropdown @command="userMenu"
          ><button class="user-trigger">
            <span class="avatar">{{
              session.user?.displayName.slice(0, 1)
            }}</span
            >{{ session.user?.displayName }} ▾
          </button>
          <template #dropdown
            ><el-dropdown-menu
              ><el-dropdown-item command="profile">个人中心</el-dropdown-item
              ><el-dropdown-item command="logout"
                >退出登录</el-dropdown-item
              ></el-dropdown-menu
            ></template
          >
        </el-dropdown>
      </header>
      <main class="content">
        <div class="page-title">
          <h1>{{ title }}</h1>
          <el-select
            v-if="ws.terms.length"
            v-model="ws.termId"
            aria-label="当前学期"
            @change="ws.updateWeek"
            ><el-option
              v-for="t in ws.terms"
              :key="t.id"
              :label="t.name"
              :value="t.id"
          /></el-select>
        </div>
        <div v-if="loading" class="state">正在加载学期…</div>
        <div v-else-if="error" class="state" role="alert">
          {{ error }} <el-button @click="init">重试</el-button>
        </div>
        <Admin
          v-else-if="key.startsWith('manage/')"
          :key="key"
          :resource="key.split('/')[1]"
        />
        <div v-else-if="key === 'profile'" class="panel profile">
          <span class="profile-avatar">{{
            session.user?.displayName.slice(0, 1)
          }}</span>
          <h2>{{ session.user?.displayName }}</h2>
          <p>{{ roleName }} · {{ session.user?.username }}</p>
          <dl>
            <template
              v-for="(label, k) in {
                studentNo: '学号',
                teacherNo: '工号',
                className: '班级',
                majorName: '专业',
                collegeName: '学院',
              }"
              :key="k"
              ><template v-if="session.user?.profile?.[k]"
                ><dt>{{ label }}</dt>
                <dd>{{ session.user.profile[k] }}</dd></template
              ></template
            >
          </dl>
        </div>
        <div v-else-if="!ws.termId && key !== 'notices'" class="state">
          暂无学期，请由管理员创建学期并设置选课窗口。
        </div>
        <Home v-else-if="key === 'home'" :key="ws.role + ws.termId" />
        <Catalog v-else-if="key === 'catalog'" :key="ws.termId" />
        <Timetable v-else-if="key === 'timetable'" :key="ws.termId" />
        <RecordsView v-else :view="key" :key="key + ws.termId" />
      </main>
    </div>
  </div>
</template>
