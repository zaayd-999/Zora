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
import {
  login,
  register,
  requestPasswordRecovery,
  resetPassword,
  sendRegistrationCode,
  verifyPasswordResetCode,
  verifyRegistrationCode,
} from "@/graphql/auth";
import { Eye, EyeOff } from "lucide-react";
import type { AuthSession } from "@/graphql/authSession";

type LoginPageProps = {
  onLogin: (session: AuthSession) => void;
};

type SignupStep = "email" | "verify" | "account";
type RecoveryStep = "request" | "verify" | "reset";
type AuthMode = "login" | "signup" | "recovery";

export default function LoginPage({ onLogin }: LoginPageProps) {
  const [mode, setMode] = useState<AuthMode>("login");
  const [signupStep, setSignupStep] = useState<SignupStep>("email");
  const [recoveryStep, setRecoveryStep] = useState<RecoveryStep>("request");
  const [usernameOrEmail, setUsernameOrEmail] = useState("");
  const [recoveryIdentifier, setRecoveryIdentifier] = useState("");
  const [recoveryCode, setRecoveryCode] = useState("");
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

  function switchMode(nextMode: AuthMode) {
    setError(null);
    setNotice(null);
    resetSignup();
    setRecoveryStep("request");
    setRecoveryIdentifier(nextMode === "recovery" ? usernameOrEmail.trim() : "");
    setRecoveryCode("");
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
      } else if (mode === "recovery") {
        const identifier = recoveryIdentifier.trim();
        if (recoveryStep === "request") {
          await requestPasswordRecovery(identifier);
          setRecoveryStep("verify");
          setNotice("If the account exists, a 12-digit code has been sent to its email address.");
        } else if (recoveryStep === "verify") {
          await verifyPasswordResetCode(identifier, recoveryCode);
          setRecoveryCode("");
          setRecoveryStep("reset");
          setNotice("Code verified. Choose a new password.");
        } else {
          await resetPassword(identifier, password);
          switchMode("login");
          setUsernameOrEmail(identifier);
          setNotice("Your password was reset. Sign in with your new password.");
        }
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

  const submitDisabled = isSubmitting || (mode === "login"
    ? !usernameOrEmail.trim() || !password
    : mode === "recovery"
      ? recoveryStep === "request"
        ? !recoveryIdentifier.trim()
        : recoveryStep === "verify"
          ? !/^\d{12}$/.test(recoveryCode)
          : password.length < 8 || password !== confirmPassword ||
            new TextEncoder().encode(password).length > 72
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
        bgcolor: "#ededed",
        backgroundImage:
          "radial-gradient(circle at 15% 15%, rgba(201, 71, 53, 0.12), transparent 34%), radial-gradient(circle at 88% 85%, rgba(237, 118, 47, 0.10), transparent 30%)",
      }}
    >
      <Box sx={{ width: "100%", maxWidth: 430 }}>
        

        <Paper
          variant="outlined"
          sx={{
            p: { xs: 3, sm: 4 },
            borderColor: "#e8e5df",
            borderRadius: 3,
            boxShadow: "0 18px 48px rgba(28, 48, 77, 0.08)",
          }}
        >
          <Typography component="h1" sx={{ fontSize: 32, fontWeight: 800, color: "#252525" }}>
            {mode === "login" ? "Welcome back" : mode === "signup" ? "Create your account" : "Reset your password"}
          </Typography>
          <Typography sx={{ mt: 0.75, mb: 3, color: "#687080", fontSize: 14 }}>
            {mode === "login"
              ? ""
              : mode === "recovery"
                ? recoveryStep === "request"
                  ? "Enter your username or email to request a recovery code."
                  : recoveryStep === "verify"
                    ? "Enter the 12-digit code sent to your account email. Codes expire after 15 minutes."
                    : "Choose a new password for your account."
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
                  sx={{ mb: 3, color: "#c05b09", fontFamily:"sans-serif" }}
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
                            {showPassword ? <EyeOff size={20} /> : <Eye size={20} />}
                          </IconButton>
                        </InputAdornment>
                      ),
                    },
                  }}
                />
                <Box sx={{ textAlign: "right", mb: 2 }}>
                  <Button
                    type="button"
                    size="small"
                    disabled={isSubmitting}
                    onClick={() => switchMode("recovery")}
                    sx={{ textTransform: "none", color: "#bd4937" }}
                  >
                    Forgot password?
                  </Button>
                </Box>
              </>
            )}

            {mode === "recovery" && recoveryStep === "request" && (
              <TextField
                fullWidth
                required
                autoFocus
                autoComplete="username"
                label="Username or email"
                value={recoveryIdentifier}
                onChange={(event) => setRecoveryIdentifier(event.target.value)}
                disabled={isSubmitting}
                sx={{ mb: 2.5 }}
              />
            )}

            {mode === "recovery" && recoveryStep === "verify" && (
              <TextField
                fullWidth
                required
                autoFocus
                autoComplete="one-time-code"
                label="12-digit recovery code"
                value={recoveryCode}
                onChange={(event) => setRecoveryCode(event.target.value.replace(/\D/g, "").slice(0, 12))}
                disabled={isSubmitting}
                slotProps={{ htmlInput: { inputMode: "numeric", maxLength: 12 } }}
                helperText="Check the email linked to your account."
                sx={{ mb: 2.5 }}
              />
            )}

            {mode === "recovery" && recoveryStep === "reset" && (
              <>
                <TextField
                  fullWidth
                  required
                  autoFocus
                  autoComplete="new-password"
                  label="New password"
                  type={showPassword ? "text" : "password"}
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  disabled={isSubmitting}
                  helperText="Use at least 8 characters, up to 72 UTF-8 bytes."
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
                  label="Confirm new password"
                  type={showPassword ? "text" : "password"}
                  value={confirmPassword}
                  onChange={(event) => setConfirmPassword(event.target.value)}
                  disabled={isSubmitting}
                  error={confirmPassword.length > 0 && password !== confirmPassword}
                  helperText={confirmPassword.length > 0 && password !== confirmPassword ? "Passwords do not match." : undefined}
                  sx={{ mb: 2.5 }}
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
                  label="Confirm your password"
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
                  : mode === "recovery"
                    ? recoveryStep === "request"
                      ? "Send recovery code"
                      : recoveryStep === "verify"
                        ? "Verify code"
                        : "Reset password"
                  : signupStep === "email"
                    ? "Send verification code"
                    : signupStep === "verify"
                      ? "Verify email"
                      : "Create account"}
            </Button>
          </Box>

          {mode === "recovery" && recoveryStep === "request" && (
            <Button
              fullWidth
              type="button"
              disabled={isSubmitting || !recoveryIdentifier.trim()}
              onClick={() => {
                setError(null);
                setNotice(null);
                setRecoveryStep("verify");
              }}
              sx={{ mt: 1.5, textTransform: "none", color: "#bd4937" }}
            >
              I already have a recovery code
            </Button>
          )}

          {mode === "recovery" && recoveryStep !== "request" && (
            <Box sx={{ display: "flex", justifyContent: "space-between", mt: 1.5 }}>
              <Button
                size="small"
                disabled={isSubmitting}
                onClick={() => {
                  setError(null);
                  setNotice(null);
                  setRecoveryCode("");
                  setPassword("");
                  setConfirmPassword("");
                  setRecoveryStep("request");
                }}
                sx={{ textTransform: "none" }}
              >
                Start over
              </Button>
              {recoveryStep === "verify" && (
                <Button
                  size="small"
                  disabled={isSubmitting}
                  onClick={async () => {
                    setError(null);
                    setNotice(null);
                    setIsSubmitting(true);
                    try {
                      await requestPasswordRecovery(recoveryIdentifier.trim());
                      setNotice("If the account exists, check its email for a valid code. A new code may take a minute.");
                    } catch (err) {
                      setError(err instanceof Error ? err.message : "Could not request another code.");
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
            {mode === "login" ? "New to Zora? " : mode === "signup" ? "Already have an account? " : "Remember your password? "}
            <Button
              size="small"
              onClick={() => switchMode(mode === "login" ? "signup" : "login")}
              sx={{ p: 0, minWidth: "auto", color: "#bd4937", textTransform: "none", fontWeight: 600 }}
            >
              {mode === "login" ? "Create account" : "Sign in"}
            </Button>
          </Typography>
        </Paper>
      </Box>
    </Box>
  );
}
