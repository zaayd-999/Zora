import { graphqlRequest } from "@/graphql/client";
import type { AuthSession, AuthUser } from "@/graphql/authSession";

const USER_FIELDS = /* GraphQL */ `
  id
  username
  email
  createdAt
`;

const LOGIN = /* GraphQL */ `
  mutation Login($input: LoginInput!) {
    login(input: $input) {
      data {
        user {
          ${USER_FIELDS}
        }
      }
    }
  }
`;

const REGISTER = /* GraphQL */ `
  mutation Register($input: RegisterInput!) {
    register(input: $input) { data { ${USER_FIELDS} } }
  }
`;

const ME = /* GraphQL */ `
  query Me {
    me {
      ${USER_FIELDS}
    }
  }
`;

const LOGOUT = /* GraphQL */ `
  mutation Logout {
    logout {
      data
    }
  }
`;

const PASSWORD_RECOVERY = /* GraphQL */ `
  mutation PasswordRecovery($input: PasswordRecoveryInput!) {
    passwordRecovery(input: $input) {
      data
    }
  }
`;

const VERIFY_RESET_CODE = /* GraphQL */ `
  mutation VerifyResetCode($input: VerifyResetCodeInput!) {
    verifyResetCode(input: $input) {
      data
    }
  }
`;

const RESET_PASSWORD = /* GraphQL */ `
  mutation ResetPassword($input: ResetPasswordInput!) {
    resetPassword(input: $input) {
      data
    }
  }
`;

type UserData = Omit<AuthUser, "role">;

function displayUser(user: UserData): AuthUser {
  return { ...user, role: "viewer" };
}

export async function login(
  usernameOrEmail: string,
  password: string,
): Promise<AuthSession> {
  const data = await graphqlRequest<{ login: { data: { user: UserData } } }>(LOGIN, {
    input: { usernameOrEmail, password },
  });

  return { user: displayUser(data.login.data.user) };
}

export async function register(input: {
  username: string;
  email: string;
  password: string;
}): Promise<UserData> {
  const data = await graphqlRequest<{ register: { data: UserData } }>(REGISTER, { input });
  return data.register.data;
}

export async function getMe(): Promise<AuthUser | null> {
  const data = await graphqlRequest<{ me: UserData | null }>(ME);
  return data.me && displayUser(data.me);
}

export async function logout(): Promise<boolean> {
  const data = await graphqlRequest<{ logout: { data: boolean } }>(LOGOUT);
  return data.logout.data;
}

export async function requestPasswordRecovery(usernameOrEmail: string): Promise<void> {
  const result = await graphqlRequest<{ passwordRecovery: { data: boolean } }>(PASSWORD_RECOVERY, {
    input: { usernameOrEmail },
  });
  if (!result.passwordRecovery.data) throw new Error("Could not request a recovery code.");
}

export async function verifyPasswordResetCode(
  usernameOrEmail: string,
  code: string,
): Promise<void> {
  const result = await graphqlRequest<{ verifyResetCode: { data: boolean } }>(VERIFY_RESET_CODE, {
    input: { usernameOrEmail, code },
  });
  if (!result.verifyResetCode.data) throw new Error("The recovery code could not be verified.");
}

export async function resetPassword(usernameOrEmail: string, password: string): Promise<void> {
  const result = await graphqlRequest<{ resetPassword: { data: boolean } }>(RESET_PASSWORD, {
    input: { usernameOrEmail, password },
  });
  if (!result.resetPassword.data) throw new Error("Could not reset the password.");
}
