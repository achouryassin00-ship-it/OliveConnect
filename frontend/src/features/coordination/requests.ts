import { apiRequest } from "../../api/client";
import { bearer } from "../../api/auth";
import type { ApiPage } from "../../types/api";

export function request<T>(
  token: string,
  path: string,
  body?: object,
  signal?: AbortSignal,
) {
  return apiRequest<T>(path, {
    headers: bearer(token),
    signal,
    method: body ? "POST" : "GET",
    body: body ? JSON.stringify(body) : undefined,
  });
}

export async function allPages<T>(
  token: string,
  path: string,
  signal: AbortSignal,
) {
  const rows: T[] = [];
  for (let page = 0; ; page++) {
    const separator = path.includes("?") ? "&" : "?";
    const result = await request<ApiPage<T>>(
      token,
      path + separator + "size=100&page=" + page,
      undefined,
      signal,
    );
    rows.push(...result.items);
    if (page + 1 >= result.totalPages) return rows;
  }
}
