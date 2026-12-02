import { useState, type FormEvent } from "react";
import {
  Alert,
  Box,
  Button,
  IconButton,
  InputAdornment,
  Paper,
  TextField,
  Typography,
} from "@mui/material";
import { Database, Eye, EyeOff, ShieldCheck } from "lucide-react";
import {
  login,
  register,
  sendRegistrationCode,
  verifyRegistrationCode,
} from "@/graphql/auth";
import type { AuthSession } from "@/graphql/authSession";

type LoginPageProps = {
  onLogin: (session: AuthSession) => void;
};

type SignupStep = "email" | "verify" | "account";

export default function LoginPage({ onLogin }: LoginPageProps) {
  const [mode, setMode] = useState<"login" | "signup">("login");
  const [signupStep, setSignupStep] = useState<SignupStep>("email");
  const [usernameOrEmail, setUsernameOrEmail] = useState("");
  const [email, setEmail] = useState("");
  const [username, setUsername] = useState("");
  const [verificationCode, setVerificationCode] = useState("");
  const [verificationToken, setVerificationToken] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  function resetSignup() {
    setSignupStep("email");
    setEmail("");
    setUsername("");
    setVerificationCode("");
    setVerificationToken("");
    setPassword("");
    setConfirmPassword("");
  }

  function switchMode(nextMode: "login" | "signup") {
    setError(null);
    setNotice(null);
    resetSignup();
    setUsernameOrEmail("");
    setPassword("");
    setConfirmPassword("");
    setMode(nextMode);
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setNotice(null);
    setIsSubmitting(true);

    try {
      if (mode === "login") {
        onLogin(await login(usernameOrEmail.trim(), password));
      } else if (signupStep === "email") {
        await sendRegistrationCode(email.trim().toLowerCase());
        setSignupStep("verify");
        setNotice("If this email can be registered, a verification code has been sent.");
      } else if (signupStep === "verify") {
        const token = await verifyRegistrationCode(
          email.trim().toLowerCase(),
          verificationCode,
        );
        setVerificationToken(token);
        setSignupStep("account");
        setNotice("Email verified. Create your account password.");
      } else {
        onLogin(
          await register({
            username: username.trim(),
            email: email.trim().toLowerCase(),
            password,
            verificationToken,
          }),
        );
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "The request failed. Please try again.");
    } finally {
      setIsSubmitting(false);
    }
  }

  const submitDisabled =
    isSubmitting ||
    (mode === "login"
      ? !usernameOrEmail.trim() || !password
      : signupStep === "email"
        ? !email.trim()
        : signupStep === "verify"
          ? !/^\d{6}$/.test(verificationCode)
          : username.trim().length < 3 ||
            password.length < 8 ||
            password !== confirmPassword);

  return (
    <Box
      component="main"
      sx={{
        minHeight: "100vh",
        display: "grid",
        placeItems: "center",
        px: 2,
        py: 5,
        bgcolor: "#f6f5f2",
        backgroundImage:
          "radial-gradient(circle at 15% 15%, rgba(201, 71, 53, 0.12), transparent 34%), radial-gradient(circle at 88% 85%, rgba(237, 118, 47, 0.10), transparent 30%)",
      }}
    >
      <Box sx={{ width: "100%", maxWidth: 430 }}>
        <Box sx={{ display: "flex", alignItems: "center", gap: 1.25, mb: 3 }}>
          <Box
            sx={{
              display: "grid",
              placeItems: "center",
              width: 42,
              height: 42,
              borderRadius: 2,
              color: "#fff",
              bgcolor: "#c94735",
            }}
          >
            <Database size={22} aria-hidden="true" />
          </Box>
          <Box>
            <Typography sx={{ fontSize: 20, fontWeight: 700, color: "#252525" }}>
              OraNexus
            </Typography>
            <Typography sx={{ fontSize: 11, letterSpacing: 1.1, color: "#687080" }}>
              DATABASE WORKSPACE
            </Typography>
          </Box>
        </Box>

        <Paper
          variant="outlined"
          sx={{
            p: { xs: 3, sm: 4 },
            borderColor: "#e8e5df",
            borderRadius: 3,
            boxShadow: "0 18px 48px rgba(28, 48, 77, 0.08)",
          }}
        >
          <Typography component="h1" sx={{ fontSize: 25, fontWeight: 700, color: "#252525" }}>
            {mode === "login" ? "Welcome back" : "Create your account"}
          </Typography>
          <Typography sx={{ mt: 0.75, mb: 3, color: "#687080", fontSize: 14 }}>
            {mode === "login"
              ? "Sign in to manage your database workspace."
              : signupStep === "email"
                ? "Start with your email. We’ll send you a verification code."
                : signupStep === "verify"
                  ? `Enter the code sent to ${email}.`
                  : "Set your username and password to finish signing up."}
          </Typography>

          {error && (
            <Alert severity="error" sx={{ mb: 2 }} role="alert">
              {error}
            </Alert>
          )}
          {notice && (
            <Alert severity="success" sx={{ mb: 2 }} role="status">
              {notice}
            </Alert>
          )}

          <Box component="form" onSubmit={handleSubmit} noValidate>
            {mode === "login" && (
              <>
                <TextField
                  fullWidth
                  required
                  autoFocus
                  autoComplete="username"
                  label="Username or email"
                  value={usernameOrEmail}
                  onChange={(event) => setUsernameOrEmail(event.target.value)}
                  disabled={isSubmitting}
                  sx={{ mb: 2.25 }}
                />
                <TextField
                  fullWidth
                  required
                  autoComplete="current-password"
                  label="Password"
                  type={showPassword ? "text" : "password"}
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  disabled={isSubmitting}
                  sx={{ mb: 2.5 }}
                  slotProps={{
                    input: {
                      endAdornment: (
                        <InputAdornment position="end">
                          <IconButton
                            type="button"
                            aria-label={showPassword ? "Hide password" : "Show password"}
                            onClick={() => setShowPassword((visible) => !visible)}
                            edge="end"
                          >
                            {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                          </IconButton>
                        </InputAdornment>
                      ),
                    },
                  }}
                />
              </>
            )}

            {mode === "signup" && signupStep === "email" && (
              <TextField
                fullWidth
                required
                autoFocus
                autoComplete="email"
                type="email"
                label="Email address"
                value={email}
                onChange={(event) => setEmail(event.target.value)}
                disabled={isSubmitting}
                sx={{ mb: 2.5 }}
              />
            )}

            {mode === "signup" && signupStep === "verify" && (
              <TextField
                fullWidth
                required
                autoFocus
                autoComplete="one-time-code"
                label="6-digit verification code"
                value={verificationCode}
                onChange={(event) =>
                  setVerificationCode(event.target.value.replace(/\D/g, "").slice(0, 6))
                }
                disabled={isSubmitting}
                slotProps={{ htmlInput: { inputMode: "numeric", maxLength: 6 } }}
                sx={{ mb: 1 }}
              />
            )}

            {mode === "signup" && signupStep === "account" && (
              <>
                <TextField
                  fullWidth
                  required
                  autoFocus
                  autoComplete="username"
                  label="Username"
                  value={username}
                  onChange={(event) => setUsername(event.target.value)}
                  disabled={isSubmitting}
                  slotProps={{ htmlInput: { minLength: 3, maxLength: 50 } }}
                  sx={{ mb: 2 }}
                />
                <TextField
                  fullWidth
                  required
                  autoComplete="new-password"
                  label="Password"
                  type={showPassword ? "text" : "password"}
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  disabled={isSubmitting}
                  helperText="Use at least 8 characters."
                  sx={{ mb: 2 }}
                  slotProps={{
                    input: {
                      endAdornment: (
                        <InputAdornment position="end">
                          <IconButton
                            type="button"
                            aria-label={showPassword ? "Hide password" : "Show password"}
                            onClick={() => setShowPassword((visible) => !visible)}
                            edge="end"
                          >
                            {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                          </IconButton>
                        </InputAdornment>
                      ),
                    },
                  }}
                />
                <TextField
                  fullWidth
                  required
                  autoComplete="new-password"
                  label="Confirm password"
                  type={showPassword ? "text" : "password"}
                  value={confirmPassword}
                  onChange={(event) => setConfirmPassword(event.target.value)}
                  disabled={isSubmitting}
                  error={confirmPassword.length > 0 && password !== confirmPassword}
                  helperText={
                    confirmPassword.length > 0 && password !== confirmPassword
                      ? "Passwords do not match."
                      : undefined
                  }
                  sx={{ mb: 2.5 }}
                />
              </>
            )}

            <Button
              fullWidth
              type="submit"
              variant="contained"
              disabled={submitDisabled}
              sx={{
                minHeight: 48,
                borderRadius: 1.5,
                bgcolor: "#c94735",
                fontWeight: 600,
                textTransform: "none",
                "&:hover": { bgcolor: "#a93d30" },
              }}
            >
              {isSubmitting
                ? "Please wait..."
                : mode === "login"
                  ? "Sign in"
                  : signupStep === "email"
                    ? "Send verification code"
                    : signupStep === "verify"
                      ? "Verify email"
                      : "Create account"}
            </Button>
          </Box>

          {mode === "signup" && signupStep !== "email" && (
            <Box sx={{ display: "flex", justifyContent: "space-between", mt: 1.5 }}>
              <Button
                size="small"
                disabled={isSubmitting}
                onClick={() => {
                  setError(null);
                  setNotice(null);
                  if (signupStep === "account") {
                    resetSignup();
                  } else {
                    setVerificationCode("");
                    setSignupStep("email");
                  }
                }}
                sx={{ textTransform: "none" }}
              >
                Back
              </Button>
              {signupStep === "verify" && (
                <Button
                  size="small"
                  disabled={isSubmitting}
                  onClick={async () => {
                    setError(null);
                    setNotice(null);
                    setIsSubmitting(true);
                    try {
                      await sendRegistrationCode(email.trim().toLowerCase());
                      setNotice("If this email can be registered, a new code has been sent.");
                    } catch (err) {
                      setError(err instanceof Error ? err.message : "Could not resend the code.");
                    } finally {
                      setIsSubmitting(false);
                    }
                  }}
                  sx={{ textTransform: "none" }}
                >
                  Resend code
                </Button>
              )}
            </Box>
          )}

          <Typography sx={{ mt: 2.5, textAlign: "center", color: "#687080", fontSize: 13 }}>
            {mode === "login" ? "New to OraNexus? " : "Already have an account? "}
            <Button
              size="small"
              onClick={() => switchMode(mode === "login" ? "signup" : "login")}
              sx={{ p: 0, minWidth: "auto", color: "#bd4937", textTransform: "none", fontWeight: 600 }}
            >
              {mode === "login" ? "Create account" : "Sign in"}
            </Button>
          </Typography>
        </Paper>

        <Box sx={{ display: "flex", justifyContent: "center", alignItems: "center", gap: 0.75, mt: 2.5 }}>
          <ShieldCheck size={15} color="#687080" aria-hidden="true" />
          <Typography sx={{ fontSize: 12, color: "#687080" }}>
            Secure sign-in protected by JWT authentication
          </Typography>
        </Box>
      </Box>
    </Box>
  );
}
