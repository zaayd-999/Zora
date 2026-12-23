import { graphqlRequest } from '@/graphql/client';

export type ContainerOption = { name: string; openMode: string };
export type ContainerCatalog = { current: string; containers: ContainerOption[] };
export type OracleTarget = { serverId: string; container: string };

// Local UI key only. The API always receives the two values separately.
export function targetKey(target: OracleTarget): string {
  return target.serverId && target.container ? target.serverId + '/' + target.container : '';
}
export function targetParams(key: string): { serverId: string; container: string | null } {
  const [serverId, container] = key.split('/');
  return { serverId, container: container || null };
}
export async function getContainers(serverId: string): Promise<ContainerCatalog> {
  return (await graphqlRequest<{oracleContainers: ContainerCatalog}>(
    'query($serverId:ID!){oracleContainers(serverId:$serverId){current containers{name openMode}}}', {serverId}
  )).oracleContainers;
}
