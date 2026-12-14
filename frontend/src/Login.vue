<script setup lang="ts">
import { ref } from "vue";
import { useRouter } from "vue-router";
import { useSession } from "./session";
import { errorText } from "./api";

const username = ref(""),
  password = ref(""),
  busy = ref(false),
  error = ref("");
const session = useSession(),
  router = useRouter();
async function submit() {
  if (busy.value) return;
  error.value = "";
  busy.value = true;
  try {
    await session.login(username.value.trim(), password.value);
    await router.replace("/");
  } catch (e) {
    error.value = errorText(e);
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <main class="login-layout">
    <section class="cover">
      <div class="brand">
        <span class="mark" aria-hidden="true">S</span> SmartCourse
      </div>
      <h1>高校学生<br />选课与调课系统</h1>
      <div class="cover-grid" aria-hidden="true"></div>
    </section>
    <section class="login-form">
      <form @submit.prevent="submit">
        <h2>登录教务平台</h2>
        <label for="username">账号</label>
        <el-input
          id="username"
          v-model="username"
          autocomplete="username"
          placeholder="请输入教务账号"
          maxlength="64"
          required
        />
        <label for="password">密码</label>
        <el-input
          id="password"
          v-model="password"
          type="password"
          autocomplete="current-password"
          placeholder="请输入密码"
          show-password
          maxlength="128"
          required
        />
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <el-button native-type="submit" type="primary" :loading="busy"
          >登录</el-button
        >
      </form>
    </section>
  </main>
</template>
