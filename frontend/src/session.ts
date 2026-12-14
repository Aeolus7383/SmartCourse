import { defineStore } from "pinia";
import { ref } from "vue";
import { get, post, type Session, type User } from "./api";

export const useSession = defineStore("session", () => {
  const user = ref<User | null>(null);
  async function login(username: string, password: string) {
    const session = await post<Session>("/auth/login", { username, password });
    sessionStorage.setItem("smartcourse.token", session.token);
    user.value = session.user;
  }
  async function restore() {
    if (!user.value && sessionStorage.getItem("smartcourse.token"))
      user.value = await get<User>("/auth/me");
  }
  function clear() {
    sessionStorage.removeItem("smartcourse.token");
    user.value = null;
  }
  async function logout() {
    await post("/auth/logout");
    clear();
  }
  return { user, login, restore, logout, clear };
});
