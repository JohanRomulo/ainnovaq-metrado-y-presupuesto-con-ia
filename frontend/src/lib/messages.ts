import es from "../../messages/es.json";

export const messages = es;

export function errorMessage(code: string | undefined): string {
  const errors = messages.errors as Record<string, string>;
  return (code && errors[code]) || errors.UNKNOWN;
}
