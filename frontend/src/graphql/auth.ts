import { graphqlRequest } from "@/graphql/client";
import type { AuthSession, AuthUser } from "@/graphql/authSession";

const USER_FIELDS = /* GraphQL */ `
  id
  username
  email
  createdAt
  role
`;

const LOGIN = /* GraphQL */ `
  mutation Login($input: LoginInput!) {
    login(input: $input) {
      data {
        accessToken
        user {
          ${USER_FIELDS}
        }
      }
    }
  }
`;

const SEND_REGISTRATION_CODE = /* GraphQL */ `
  mutation SendRegistrationCode($input: RegistrationCodeInput!) {
    sendRegistrationCode(input: $input)
  }
`;

const VERIFY_REGISTRATION_CODE = /* GraphQL */ `
  mutation VerifyRegistrationCode($input: VerifyRegistrationCodeInput!) {
    verifyRegistrationCode(input: $input)
  }
`;

const REGISTER = /* GraphQL */ `
  mutation Register($input: RegisterInput!) {
    register(input: $input) {
      data {
        accessToken
        user {
          ${USER_FIELDS}
        }
      }
    }
  }
`;

const REFRESH_TOKEN = /* GraphQL */ `
  mutation RefreshToken {
    refreshToken {
      data {
        accessToken
        user {
          ${USER_FIELDS}
        }
      }
    }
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

export async function login(
  usernameOrEmail: string,
  password: string,
): Promise<AuthSession> {
  const data = await graphqlRequest<{ login: { data: AuthSession } }>(LOGIN, {
    input: { usernameOrEmail, password },
  });

  return data.login.data;
}

export async function sendRegistrationCode(email: string): Promise<void> {
  const data = await graphqlRequest<{ sendRegistrationCode: boolean }>(
    SEND_REGISTRATION_CODE,
    { input: { email } },
  );
  if (!data.sendRegistrationCode) {
    throw new Error("Could not send a verification code. Please try again.");
  }
}

export async function verifyRegistrationCode(
  email: string,
  code: string,
): Promise<string> {
  const data = await graphqlRequest<{ verifyRegistrationCode: string }>(
    VERIFY_REGISTRATION_CODE,
    { input: { email, code } },
  );
  return data.verifyRegistrationCode;
}

export async function register(input: {
  username: string;
  email: string;
  password: string;
  verificationToken: string;
}): Promise<AuthSession> {
  const data = await graphqlRequest<{ register: { data: AuthSession } }>(REGISTER, { input });
  return data.register.data;
}

export async function refreshAuthSession(): Promise<AuthSession> {
  const data = await graphqlRequest<{ refreshToken: { data: AuthSession } }>(REFRESH_TOKEN);
  return data.refreshToken.data;
}

export async function getMe(): Promise<AuthUser> {
  const data = await graphqlRequest<{ me: AuthUser }>(ME);
  return data.me;
}

export async function logout(): Promise<boolean> {
  const data = await graphqlRequest<{ logout: { data: boolean } }>(LOGOUT);
  return data.logout.data;
}
