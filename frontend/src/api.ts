import axios from "axios";

export interface User {
  id: string;
  username: string;
  displayName: string;
  profile: Record<string, string> | null;
  role: "STUDENT" | "TEACHER" | "ADMIN";
}
export interface Session {
  token: string;
  user: User;
}
export interface Term {
  id: string;
  name: string;
  weekOneMonday: string;
  weekCount: number;
}
export interface Category {
  id: string;
  name: string;
}
export interface Meeting {
  id: string;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  room: string;
  weeks: number[];
}
export interface Section {
  id: string;
  code: string;
  termId: string;
  courseId: string;
  courseName: string;
  teacherName: string;
  categoryName: string;
  kind: "REQUIRED" | "ELECTIVE";
  credits: number;
  capacity: number;
  selectedCount: number;
  remaining: number;
  utilization: number;
  meetings: Meeting[];
}
export interface Page<T> {
  items: T[];
  total: number;
  page: number;
  size: number;
}
interface Envelope<T> {
  code: string;
  message: string;
  data: T;
}
export const http = axios.create({ baseURL: "/api", timeout: 12000 });
http.interceptors.request.use((config) => {
  const token = sessionStorage.getItem("smartcourse.token");
  if (token) config.headers.Authorization = "Bearer " + token;
  return config;
});
export async function get<T>(
  path: string,
  params?: object,
  signal?: AbortSignal,
) {
  return (await http.get<Envelope<T>>(path, { params, signal })).data.data;
}
export async function post<T>(path: string, body?: object) {
  return (await http.post<Envelope<T>>(path, body)).data.data;
}
export function errorText(error: unknown) {
  return axios.isAxiosError(error)
    ? error.response?.data?.message || "无法连接服务，请检查后重试"
    : "操作失败，请重试";
}
