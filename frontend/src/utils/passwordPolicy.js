export const PASSWORD_HELP = 'Mật khẩu cần ít nhất 12 ký tự và không quá 72 byte UTF-8.';
export const validPassword = (value) =>
  typeof value === 'string' &&
  [...value].length >= 12 &&
  value.trim().length > 0 &&
  new TextEncoder().encode(value).length <= 72;
