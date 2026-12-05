/**
 * Brightway's own WhatsApp support number, set at build time as NEXT_PUBLIC_WHATSAPP_NUMBER
 * (international format, digits only, for example 27821234567).
 * When it is not set or looks wrong, this returns null and pages hide the WhatsApp links
 * instead of showing a button that goes nowhere.
 */
export function supportWhatsappUrl(): string | null {
  const digits = (process.env.NEXT_PUBLIC_WHATSAPP_NUMBER || "").replace(/\D/g, "");
  if (digits.length < 10) return null;
  return `https://wa.me/${digits}`;
}
