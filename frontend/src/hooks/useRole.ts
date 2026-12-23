import { getAuthSession } from "@/graphql/authSession";

export type UserRole = 'admin' | 'viewer';

export function useRole(): UserRole {
  return getAuthSession()?.user.role ?? 'viewer';
}
