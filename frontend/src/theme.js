export function resolveTheme(preference, systemDark) {
  return preference === 'dark' || preference === 'light' ? preference : systemDark ? 'dark' : 'light';
}
