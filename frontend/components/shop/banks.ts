/**
 * South African banks with their published universal branch codes, used to pre-fill the branch code.
 * The owner can always change it; the form tells them to check with their bank.
 */
export const SA_BANKS: { name: string; branchCode: string }[] = [
  { name: "Absa", branchCode: "632005" },
  { name: "African Bank", branchCode: "430000" },
  { name: "Bank Zero", branchCode: "888000" },
  { name: "Capitec", branchCode: "470010" },
  { name: "Capitec Business", branchCode: "450105" },
  { name: "Discovery Bank", branchCode: "679000" },
  { name: "FNB", branchCode: "250655" },
  { name: "Investec", branchCode: "580105" },
  { name: "Nedbank", branchCode: "198765" },
  { name: "Standard Bank", branchCode: "051001" },
  { name: "TymeBank", branchCode: "678910" },
];

export const ACCOUNT_TYPES: { value: string; label: string }[] = [
  { value: "CHEQUE", label: "Cheque / current" },
  { value: "SAVINGS", label: "Savings" },
  { value: "TRANSMISSION", label: "Transmission" },
  { value: "BUSINESS", label: "Business" },
];

export function accountTypeLabel(value: string) {
  return ACCOUNT_TYPES.find((t) => t.value === value)?.label ?? value;
}
