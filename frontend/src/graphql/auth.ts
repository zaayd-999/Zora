import { graphqlRequest } from "@/graphql/client";
import type { AuthSession } from "@/graphql/authSession";

const LOGIN = /* GraphQL */ `
  mutation Login($input: LoginInput!) {
    login(input: $input) {
      accessToken
      refreshToken
      user {
        id
        username
        email
        createdAt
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
      accessToken
      refreshToken
      user {
        id
        username
        email
        createdAt
      }
    }
  }
`;

export async function login(
  usernameOrEmail: string,
  password: string,
): Promise<AuthSession> {
  const data = await graphqlRequest<{ login: AuthSession }>(LOGIN, {
    input: { usernameOrEmail, password },
  });

  return data.login;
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
  const data = await graphqlRequest<{ register: AuthSession }>(REGISTER, { input });
  return data.register;
}
