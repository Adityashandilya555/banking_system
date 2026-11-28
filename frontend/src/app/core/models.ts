export type Role = 'CUSTOMER' | 'ADMIN';
export interface Session { token: string; username: string; role: Role; customerId: number | null; }
export interface Account {
  id: number; accountNumber: string; type: 'SAVINGS' | 'CURRENT'; balance: number;
  interestRate: number; status: 'ACTIVE' | 'FROZEN' | 'CLOSED'; openedAt: string;
  customerId: number; customerName: string;
}
export interface Customer { id: number; fullName: string; email: string; phone: string; createdAt: string; }
export interface Txn {
  id: number; type: string; amount: number; balanceAfter: number; reference: string;
  counterpartyAccount: string | null; description: string; createdAt: string;
}
export interface Statement { account: Account; openingBalance: number; closingBalance: number; transactions: Txn[]; }
export interface InterestRunResult { period: string; accountsCredited: number; totalInterest: number; }

// Ask CoreBank agent service (agent/app.py)
export interface AgentAction { step: string; reason: string; source: string; }
export interface AgentReply {
  answer: string; transfer_allowed: boolean | null; key_figures: string[]; actions: AgentAction[]; reviewer_notes: string;
}
export interface AgentStep { agent: string; output: string; seconds: number; }
export interface AgentRun { reply: AgentReply; steps: AgentStep[]; seconds: number; model_calls: number; tokens: number; model: string; provider: string; }
export interface AgentTurn { question: string; run: AgentRun; at: string; }
export interface AgentStats {
  days: number; questions: number; answered: number; median_seconds: number | null; avg_tokens: number | null;
  errors: Record<string, number>; provider: string; model: string; key_ok: boolean; key_message: string;
}
export interface Overview {
  days: number; moneyHeld: number; customers: number; newCustomers: number;
  accountsByStatus: Record<'ACTIVE' | 'FROZEN' | 'CLOSED', number>; accountsByType: Record<'SAVINGS' | 'CURRENT', number>;
  txnCount: number; txnVolume: number; moneyIn: number; moneyOut: number; transfers: number; interestThisYear: number;
  daily: { day: string; txnType: string; count: number; amount: number }[];
}
