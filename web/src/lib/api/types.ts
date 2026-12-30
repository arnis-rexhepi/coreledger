import type { components } from "./schema";

type Schemas = components["schemas"];

export type Money = Schemas["MoneyDto"];
export type Account = Schemas["AccountDto"];
export type AccountStatus = Account["status"];
export type AccountLookup = Schemas["AccountLookupDto"];
export type Transaction = Schemas["TransactionDto"];
export type TransactionType = Transaction["type"];
export type TransactionStatus = Transaction["status"];
export type Party = Schemas["PartyDto"];
export type Activity = Schemas["ActivityDto"];
export type BalancePoint = Schemas["BalancePoint"];
export type ScheduledTransfer = Schemas["ScheduledTransferDto"];
export type Frequency = ScheduledTransfer["frequency"];
export type ScheduleStatus = ScheduledTransfer["status"];
export type User = Schemas["UserDto"];
export type Role = User["role"];
export type TokenResponse = Schemas["TokenResponse"];
export type Quote = Schemas["QuoteDto"];
export type Rate = Schemas["Rate"];
export type Currency = Schemas["SupportedCurrency"];
export type Overview = Schemas["Overview"];
export type CustomerDetail = Schemas["CustomerDetail"];
export type AuditEntry = Schemas["AuditEntryDto"];
export type AuditAction = AuditEntry["action"];
export type OutboxEvent = Schemas["OutboxEventDto"];
export type ReconciliationReport = Schemas["ReconciliationReport"];

export type Page<T> = {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
};
export type DeviceSession = Schemas["Session"];
export type TwoFactorSetup = Schemas["TwoFactorSetup"];
export type Payee = Schemas["PayeeDto"];
export type RecentRecipient = Schemas["RecentRecipientDto"];
export type PaymentRequest = Schemas["PaymentRequestDto"];
export type PaymentRequestStatus = PaymentRequest["status"];
export type PublicPaymentRequest = Schemas["PublicPaymentRequestDto"];
export type TopUp = Schemas["TopUpDto"];
export type TopUpOptions = Schemas["TopUpOptions"];
