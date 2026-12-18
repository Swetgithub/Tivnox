export function passwordRuleState(password: string): { lengthOk: boolean; filled: boolean } {
  return { filled: password.length > 0, lengthOk: password.length >= 12 };
}
