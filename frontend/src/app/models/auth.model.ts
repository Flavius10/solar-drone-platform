export interface LoginRequest {
  username: string;
  password: string;
}

export interface JwtResponse {
  token: string;
  username: string;
  role: string;
  subscriptionTier: string;
}

export interface ForgotPasswordRequest {
  username: string;
}

export interface ResetPasswordConfirmRequest {
  token: string;
  newPassword: string;
}

export interface RegisterRequest {
  username: string;
  password: string;
  role: string;
  subscriptionTier: string;
}

export interface UserSummary {
  id: number;
  username: string;
  role: string;
  subscriptionTier: string;
  email?: string;
}

export interface UpdateEmailRequest {
  email: string;
}