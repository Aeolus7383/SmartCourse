import { createApp } from "vue";
import { createPinia } from "pinia";
import { createRouter, createWebHistory } from "vue-router";
import ElementPlus from "element-plus";
import zhCn from "element-plus/es/locale/lang/zh-cn";
import "element-plus/dist/index.css";
import "./style.css";
import "./portal.css";
import App from "./App.vue";
import Login from "./Login.vue";
import Portal from "./Portal.vue";
import { http } from "./api";
import { useSession } from "./session";
import { navigation } from "./navigation";

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: "/login", component: Login },
    { path: "/", redirect: "/home" },
    { path: "/:view", component: Portal },
    { path: "/manage/:resource", component: Portal },
    { path: "/:pathMatch(.*)*", redirect: "/home" },
  ],
});
const app = createApp(App);
app.use(createPinia());
const session = useSession();
http.interceptors.response.use(
  (r) => r,
  (error) => {
    if (error.response?.status === 401 && error.config?.url !== "/auth/login") {
      session.clear();
      void router.replace("/login");
    }
    return Promise.reject(error);
  },
);
router.beforeEach(async (to) => {
  if (to.path === "/login") return true;
  if (!sessionStorage.getItem("smartcourse.token")) return "/login";
  try {
    await session.restore();
  } catch {
    return "/login";
  }
  const allowed = navigation[session.user!.role.toLowerCase()];
  return allowed.some(([path]) => "/" + path === to.path) || "/home";
});
app.use(ElementPlus, { locale: zhCn }).use(router).mount("#app");
