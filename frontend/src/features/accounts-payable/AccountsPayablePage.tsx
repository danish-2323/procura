import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import {
  AccountsPayableSummary,
  AccountsPayableInvoice,
  Payment,
  PaymentBatch,
  SupplierPaymentProfile,
  RemittanceAdvice
} from '@/types';
import {
  CreditCard,
  DollarSign,
  AlertCircle,
  CheckCircle2,
  FileCheck2,
} from 'lucide-react';

export const AccountsPayablePage: React.FC = () => {
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState<'INVOICES' | 'PAYMENTS' | 'BATCHES' | 'PROFILES' | 'REMITTANCES'>('INVOICES');
  const [selectedInvoice, setSelectedInvoice] = useState<AccountsPayableInvoice | null>(null);
  const [payAmount, setPayAmount] = useState<string>('');
  const [payMethod, setPayMethod] = useState<string>('NEFT');
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // Queries
  const { data: summaryData } = useQuery<{ success: boolean; data: AccountsPayableSummary }>({
    queryKey: ['ap-summary'],
    queryFn: () => apiClient('/accounts-payable/summary'),
  });
  const summary = summaryData?.data;

  const { data: apInvoicesData } = useQuery<{ success: boolean; data: AccountsPayableInvoice[] }>({
    queryKey: ['ap-invoices'],
    queryFn: () => apiClient('/accounts-payable/invoices'),
  });
  const apInvoices = apInvoicesData?.data || [];

  const { data: paymentsData } = useQuery<{ success: boolean; data: Payment[] }>({
    queryKey: ['payments'],
    queryFn: () => apiClient('/payments'),
  });
  const payments = paymentsData?.data || [];

  const { data: batchesData } = useQuery<{ success: boolean; data: PaymentBatch[] }>({
    queryKey: ['payment-batches'],
    queryFn: () => apiClient('/payment-batches'),
  });
  const batches = batchesData?.data || [];

  const { data: profilesData } = useQuery<{ success: boolean; data: SupplierPaymentProfile[] }>({
    queryKey: ['supplier-profiles'],
    queryFn: () => apiClient('/supplier-payment-profiles'),
  });
  const profiles = profilesData?.data || [];

  const { data: remittancesData } = useQuery<{ success: boolean; data: RemittanceAdvice[] }>({
    queryKey: ['remittances'],
    queryFn: () => apiClient('/remittances'),
  });
  const remittances = remittancesData?.data || [];

  // Mutations
  const createPaymentMutation = useMutation({
    mutationFn: (payload: any) =>
      apiClient('/payments', {
        method: 'POST',
        body: JSON.stringify(payload),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['payments'] });
      queryClient.invalidateQueries({ queryKey: ['ap-invoices'] });
      queryClient.invalidateQueries({ queryKey: ['ap-summary'] });
      setSelectedInvoice(null);
      setPayAmount('');
      setFeedback({ type: 'success', text: 'Payment instruction created successfully.' });
    },
    onError: (err: any) => {
      setFeedback({ type: 'error', text: err.error?.message || err.message || 'Payment creation failed.' });
    },
  });

  const submitPaymentMutation = useMutation({
    mutationFn: (id: number) => apiClient(`/payments/${id}/submit`, { method: 'POST' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['payments'] });
      setFeedback({ type: 'success', text: 'Payment submitted for approval.' });
    },
    onError: (err: any) => setFeedback({ type: 'error', text: err.error?.message || err.message || 'Submission failed.' }),
  });

  const approvePaymentMutation = useMutation({
    mutationFn: (id: number) => apiClient(`/payments/${id}/approve`, { method: 'POST' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['payments'] });
      queryClient.invalidateQueries({ queryKey: ['ap-summary'] });
      setFeedback({ type: 'success', text: 'Payment approved.' });
    },
    onError: (err: any) => setFeedback({ type: 'error', text: err.error?.message || err.message || 'Approval failed.' }),
  });

  const executePaymentMutation = useMutation({
    mutationFn: (id: number) => apiClient(`/payments/${id}/execute`, { method: 'POST' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['payments'] });
      queryClient.invalidateQueries({ queryKey: ['ap-invoices'] });
      queryClient.invalidateQueries({ queryKey: ['ap-summary'] });
      queryClient.invalidateQueries({ queryKey: ['remittances'] });
      setFeedback({ type: 'success', text: 'Payment executed and settled via provider.' });
    },
    onError: (err: any) => setFeedback({ type: 'error', text: err.error?.message || err.message || 'Execution failed.' }),
  });

  const verifyProfileMutation = useMutation({
    mutationFn: (id: number) => apiClient(`/supplier-payment-profiles/${id}/verify`, { method: 'POST' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['supplier-profiles'] });
      setFeedback({ type: 'success', text: 'Supplier payment profile verified.' });
    },
    onError: (err: any) => setFeedback({ type: 'error', text: err.error?.message || err.message || 'Verification failed.' }),
  });

  const handleCreatePaymentSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedInvoice) return;
    const amt = parseFloat(payAmount);
    if (isNaN(amt) || amt <= 0) {
      setFeedback({ type: 'error', text: 'Enter a valid payment amount.' });
      return;
    }
    createPaymentMutation.mutate({
      supplierId: selectedInvoice.supplierId,
      departmentId: selectedInvoice.departmentId,
      paymentMethod: payMethod,
      scheduledDate: new Date().toISOString().split('T')[0],
      allocations: [
        {
          invoiceId: selectedInvoice.invoiceId,
          amount: amt,
        },
      ],
    });
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 tracking-tight flex items-center gap-2">
            <CreditCard className="w-6 h-6 text-blue-600" />
            Accounts Payable & Payment Management
          </h1>
          <p className="text-slate-500 text-sm mt-1">
            Track liabilities, authorize payment disbursements, manage batches & inspect remittance advice (Phase 6)
          </p>
        </div>
      </div>

      {/* Feedback Banner */}
      {feedback && (
        <div
          className={`p-4 rounded-xl text-sm flex items-center justify-between ${
            feedback.type === 'success'
              ? 'bg-emerald-50 text-emerald-800 border border-emerald-200'
              : 'bg-rose-50 text-rose-800 border border-rose-200'
          }`}
        >
          <span>{feedback.text}</span>
          <button onClick={() => setFeedback(null)} className="font-bold underline text-xs">
            Dismiss
          </button>
        </div>
      )}

      {/* KPI Cards */}
      <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
        <div className="bg-white p-5 rounded-xl border border-slate-200 shadow-sm">
          <div className="flex items-center justify-between text-slate-500 text-xs font-semibold uppercase">
            <span>Outstanding Payable</span>
            <DollarSign className="w-4 h-4 text-amber-500" />
          </div>
          <div className="text-2xl font-bold text-slate-900 mt-2 font-mono">
            ₹{(summary?.totalOutstandingPayable || 0).toLocaleString()}
          </div>
          <div className="text-xs text-slate-500 mt-1">
            {summary?.eligibleInvoicesCount || 0} unpaid or partial invoices
          </div>
        </div>

        <div className="bg-white p-5 rounded-xl border border-slate-200 shadow-sm">
          <div className="flex items-center justify-between text-slate-500 text-xs font-semibold uppercase">
            <span>Ready for Payment</span>
            <CheckCircle2 className="w-4 h-4 text-blue-500" />
          </div>
          <div className="text-2xl font-bold text-slate-900 mt-2 font-mono">
            ₹{(summary?.totalReadyForPayment || 0).toLocaleString()}
          </div>
          <div className="text-xs text-slate-500 mt-1">Approved invoice liabilities</div>
        </div>

        <div className="bg-white p-5 rounded-xl border border-slate-200 shadow-sm">
          <div className="flex items-center justify-between text-slate-500 text-xs font-semibold uppercase">
            <span>Paid (Last 30 Days)</span>
            <FileCheck2 className="w-4 h-4 text-emerald-500" />
          </div>
          <div className="text-2xl font-bold text-slate-900 mt-2 font-mono">
            ₹{(summary?.totalPaidThisMonth || 0).toLocaleString()}
          </div>
          <div className="text-xs text-slate-500 mt-1">Settled via Sandbox Provider</div>
        </div>

        <div className="bg-white p-5 rounded-xl border border-slate-200 shadow-sm">
          <div className="flex items-center justify-between text-slate-500 text-xs font-semibold uppercase">
            <span>Pending Approvals / Fails</span>
            <AlertCircle className="w-4 h-4 text-rose-500" />
          </div>
          <div className="text-2xl font-bold text-slate-900 mt-2">
            <span className="text-rose-600">{summary?.pendingApprovalsCount || 0}</span>
            <span className="text-slate-400 font-normal text-sm"> pending / </span>
            <span className="text-amber-600">{summary?.failedPaymentsCount || 0}</span>
            <span className="text-slate-400 font-normal text-sm"> failed</span>
          </div>
          <div className="text-xs text-slate-500 mt-1">Actionable items</div>
        </div>
      </div>

      {/* Tabs */}
      <div className="border-b border-slate-200 flex space-x-6 text-sm font-semibold text-slate-600">
        <button
          onClick={() => setActiveTab('INVOICES')}
          className={`pb-3 ${activeTab === 'INVOICES' ? 'border-b-2 border-blue-600 text-blue-600' : 'hover:text-slate-900'}`}
        >
          Payable Invoices ({apInvoices.length})
        </button>
        <button
          onClick={() => setActiveTab('PAYMENTS')}
          className={`pb-3 ${activeTab === 'PAYMENTS' ? 'border-b-2 border-blue-600 text-blue-600' : 'hover:text-slate-900'}`}
        >
          Payment Instructions ({payments.length})
        </button>
        <button
          onClick={() => setActiveTab('BATCHES')}
          className={`pb-3 ${activeTab === 'BATCHES' ? 'border-b-2 border-blue-600 text-blue-600' : 'hover:text-slate-900'}`}
        >
          Batches ({batches.length})
        </button>
        <button
          onClick={() => setActiveTab('PROFILES')}
          className={`pb-3 ${activeTab === 'PROFILES' ? 'border-b-2 border-blue-600 text-blue-600' : 'hover:text-slate-900'}`}
        >
          Supplier Bank Profiles ({profiles.length})
        </button>
        <button
          onClick={() => setActiveTab('REMITTANCES')}
          className={`pb-3 ${activeTab === 'REMITTANCES' ? 'border-b-2 border-blue-600 text-blue-600' : 'hover:text-slate-900'}`}
        >
          Remittance Advice ({remittances.length})
        </button>
      </div>

      {/* TAB 1: PAYABLE INVOICES */}
      {activeTab === 'INVOICES' && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          <div className="p-4 border-b border-slate-100 flex items-center justify-between">
            <h2 className="font-bold text-slate-800 text-sm">Invoices in Accounts Payable</h2>
            <span className="text-xs text-slate-500">Only READY_FOR_PAYMENT and PARTIALLY_PAID are eligible</span>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm text-slate-600">
              <thead className="bg-slate-50 text-slate-500 uppercase text-[11px] font-bold">
                <tr>
                  <th className="p-3">Invoice Number</th>
                  <th className="p-3">Supplier</th>
                  <th className="p-3">Department</th>
                  <th className="p-3 text-right">Approved Amount</th>
                  <th className="p-3 text-right">Paid Amount</th>
                  <th className="p-3 text-right">Outstanding</th>
                  <th className="p-3 text-center">Status</th>
                  <th className="p-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 font-normal">
                {apInvoices.map((inv) => (
                  <tr key={inv.invoiceId} className="hover:bg-slate-50/60">
                    <td className="p-3 font-semibold text-slate-900 font-mono">{inv.invoiceNumber}</td>
                    <td className="p-3">{inv.supplierName}</td>
                    <td className="p-3">{inv.departmentName}</td>
                    <td className="p-3 text-right font-mono">₹{inv.approvedAmount.toLocaleString()}</td>
                    <td className="p-3 text-right font-mono text-emerald-600">₹{inv.amountPaid.toLocaleString()}</td>
                    <td className="p-3 text-right font-mono font-bold text-slate-900">₹{inv.outstandingAmount.toLocaleString()}</td>
                    <td className="p-3 text-center">
                      <span
                        className={`px-2 py-0.5 rounded-full text-xs font-semibold ${
                          inv.paymentStatus === 'PAID'
                            ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                            : inv.paymentStatus === 'PARTIALLY_PAID'
                            ? 'bg-blue-50 text-blue-700 border border-blue-200'
                            : 'bg-amber-50 text-amber-700 border border-amber-200'
                        }`}
                      >
                        {inv.paymentStatus}
                      </span>
                    </td>
                    <td className="p-3 text-right">
                      {inv.outstandingAmount > 0 ? (
                        <button
                          onClick={() => {
                            setSelectedInvoice(inv);
                            setPayAmount(inv.outstandingAmount.toString());
                          }}
                          className="px-3 py-1 bg-blue-600 hover:bg-blue-700 text-white rounded text-xs font-semibold"
                        >
                          Disburse
                        </button>
                      ) : (
                        <span className="text-xs text-slate-400">Settled</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* TAB 2: PAYMENTS */}
      {activeTab === 'PAYMENTS' && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          <div className="p-4 border-b border-slate-100 flex items-center justify-between">
            <h2 className="font-bold text-slate-800 text-sm">Disbursement Instructions & Life Cycle</h2>
            <span className="text-xs text-slate-500">DRAFT → PENDING_APPROVAL → APPROVED → PAID</span>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm text-slate-600">
              <thead className="bg-slate-50 text-slate-500 uppercase text-[11px] font-bold">
                <tr>
                  <th className="p-3">Reference</th>
                  <th className="p-3">Supplier</th>
                  <th className="p-3 text-right">Amount</th>
                  <th className="p-3">Method</th>
                  <th className="p-3 text-center">Status</th>
                  <th className="p-3">Created By</th>
                  <th className="p-3">Approver</th>
                  <th className="p-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 font-normal">
                {payments.map((p) => (
                  <tr key={p.id} className="hover:bg-slate-50/60">
                    <td className="p-3 font-semibold text-slate-900 font-mono">{p.paymentReference}</td>
                    <td className="p-3">{p.supplierName}</td>
                    <td className="p-3 text-right font-mono font-bold">₹{p.amount.toLocaleString()}</td>
                    <td className="p-3">{p.paymentMethod}</td>
                    <td className="p-3 text-center">
                      <span
                        className={`px-2 py-0.5 rounded-full text-xs font-semibold ${
                          p.status === 'PAID'
                            ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                            : p.status === 'APPROVED'
                            ? 'bg-blue-50 text-blue-700 border border-blue-200'
                            : p.status === 'FAILED'
                            ? 'bg-rose-50 text-rose-700 border border-rose-200'
                            : p.status === 'PENDING_APPROVAL'
                            ? 'bg-amber-50 text-amber-700 border border-amber-200'
                            : 'bg-slate-100 text-slate-700'
                        }`}
                      >
                        {p.status}
                      </span>
                    </td>
                    <td className="p-3 text-xs">{p.createdByName}</td>
                    <td className="p-3 text-xs">{p.approvedByName || '-'}</td>
                    <td className="p-3 text-right space-x-1.5">
                      {p.status === 'DRAFT' && (
                        <button
                          onClick={() => submitPaymentMutation.mutate(p.id)}
                          className="px-2 py-1 bg-amber-600 hover:bg-amber-700 text-white rounded text-xs font-semibold"
                        >
                          Submit
                        </button>
                      )}
                      {p.status === 'PENDING_APPROVAL' && (
                        <button
                          onClick={() => approvePaymentMutation.mutate(p.id)}
                          className="px-2 py-1 bg-emerald-600 hover:bg-emerald-700 text-white rounded text-xs font-semibold"
                        >
                          Approve
                        </button>
                      )}
                      {(p.status === 'APPROVED' || p.status === 'SCHEDULED' || p.status === 'FAILED') && (
                        <button
                          onClick={() => executePaymentMutation.mutate(p.id)}
                          className="px-2.5 py-1 bg-blue-600 hover:bg-blue-700 text-white rounded text-xs font-semibold"
                        >
                          {p.status === 'FAILED' ? 'Retry Pay' : 'Execute'}
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* TAB 3: BATCHES */}
      {activeTab === 'BATCHES' && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm p-4">
          <h2 className="font-bold text-slate-800 text-sm mb-4">Payment Batches</h2>
          <div className="space-y-3">
            {batches.map((b) => (
              <div key={b.id} className="p-4 rounded-lg border border-slate-200 flex items-center justify-between">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono font-bold text-slate-900">{b.batchReference}</span>
                    <span className="text-xs px-2 py-0.5 rounded bg-slate-100 text-slate-700 font-semibold">{b.status}</span>
                  </div>
                  <p className="text-xs text-slate-500 mt-1">{b.batchName} · Total: ₹{b.totalAmount.toLocaleString()}</p>
                </div>
                <div className="space-x-2">
                  {b.status === 'APPROVED' && (
                    <button
                      onClick={() => apiClient(`/payment-batches/${b.id}/execute`, { method: 'POST' }).then(() => queryClient.invalidateQueries({ queryKey: ['payment-batches'] }))}
                      className="px-3 py-1 bg-blue-600 hover:bg-blue-700 text-white rounded text-xs font-semibold"
                    >
                      Execute Batch
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* TAB 4: SUPPLIER BANK PROFILES */}
      {activeTab === 'PROFILES' && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          <div className="p-4 border-b border-slate-100 flex items-center justify-between">
            <h2 className="font-bold text-slate-800 text-sm">Supplier Bank Payment Destinations (BR-34)</h2>
            <span className="text-xs text-slate-500">Unverified profiles cannot receive disbursements</span>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm text-slate-600">
              <thead className="bg-slate-50 text-slate-500 uppercase text-[11px] font-bold">
                <tr>
                  <th className="p-3">Supplier</th>
                  <th className="p-3">Beneficiary</th>
                  <th className="p-3">Bank Name</th>
                  <th className="p-3 font-mono">Masked Account</th>
                  <th className="p-3 font-mono">Routing (IFSC)</th>
                  <th className="p-3 text-center">Status</th>
                  <th className="p-3 text-right">Verification</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 font-normal">
                {profiles.map((pr) => (
                  <tr key={pr.id} className="hover:bg-slate-50/60">
                    <td className="p-3 font-semibold text-slate-900">{pr.supplierName}</td>
                    <td className="p-3">{pr.beneficiaryName}</td>
                    <td className="p-3">{pr.bankName}</td>
                    <td className="p-3 font-mono">{pr.accountNumberMasked}</td>
                    <td className="p-3 font-mono">{pr.routingIdentifier}</td>
                    <td className="p-3 text-center">
                      <span
                        className={`px-2 py-0.5 rounded-full text-xs font-semibold ${
                          pr.isVerified
                            ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                            : 'bg-rose-50 text-rose-700 border border-rose-200'
                        }`}
                      >
                        {pr.isVerified ? 'VERIFIED' : 'UNVERIFIED'}
                      </span>
                    </td>
                    <td className="p-3 text-right">
                      {!pr.isVerified ? (
                        <button
                          onClick={() => verifyProfileMutation.mutate(pr.id)}
                          className="px-3 py-1 bg-emerald-600 hover:bg-emerald-700 text-white rounded text-xs font-semibold"
                        >
                          Verify Bank Details
                        </button>
                      ) : (
                        <span className="text-xs text-slate-400">Verified by {pr.verifiedByName}</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* TAB 5: REMITTANCES */}
      {activeTab === 'REMITTANCES' && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm p-4">
          <h2 className="font-bold text-slate-800 text-sm mb-4">Remittance Advice Notices (BR-41)</h2>
          <div className="space-y-3">
            {remittances.map((r) => (
              <div key={r.id} className="p-4 rounded-lg border border-slate-200 flex items-center justify-between">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono font-bold text-slate-900">{r.remittanceReference}</span>
                    <span className="text-xs px-2 py-0.5 rounded bg-emerald-50 text-emerald-700 border border-emerald-200 font-semibold">{r.deliveryStatus}</span>
                  </div>
                  <p className="text-xs text-slate-500 mt-1">
                    Sent to: {r.recipientEmail} · Payment: {r.paymentReference} · Total: ₹{r.totalAmount.toLocaleString()} {r.currency}
                  </p>
                </div>
                <div className="text-right">
                  <span className="text-xs text-slate-400">{new Date(r.sentAt).toLocaleString()}</span>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* MODAL: DISBURSE INVOICE PAYMENT */}
      {selectedInvoice && (
        <div className="fixed inset-0 bg-slate-900/50 backdrop-blur-sm z-50 flex items-center justify-center p-4">
          <div className="bg-white rounded-xl shadow-xl max-w-md w-full p-6 border border-slate-200 space-y-4">
            <h3 className="text-lg font-bold text-slate-900">Initiate Payment Instruction</h3>
            <div className="text-xs text-slate-500 space-y-1 bg-slate-50 p-3 rounded-lg border border-slate-100">
              <div>Invoice: <span className="font-mono font-semibold text-slate-800">{selectedInvoice.invoiceNumber}</span></div>
              <div>Supplier: <span className="font-semibold text-slate-800">{selectedInvoice.supplierName}</span></div>
              <div>Approved Total: <span className="font-mono font-semibold text-slate-800">₹{selectedInvoice.approvedAmount.toLocaleString()}</span></div>
              <div>Already Paid: <span className="font-mono font-semibold text-emerald-600">₹{selectedInvoice.amountPaid.toLocaleString()}</span></div>
              <div>Max Outstanding: <span className="font-mono font-bold text-slate-900">₹{selectedInvoice.outstandingAmount.toLocaleString()}</span></div>
            </div>

            <form onSubmit={handleCreatePaymentSubmit} className="space-y-3">
              <div>
                <label className="text-xs font-semibold text-slate-700 block mb-1">Disbursement Amount (₹)</label>
                <input
                  type="number"
                  step="0.01"
                  max={selectedInvoice.outstandingAmount}
                  value={payAmount}
                  onChange={(e) => setPayAmount(e.target.value)}
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg font-mono focus:ring-2 focus:ring-blue-500"
                  required
                />
              </div>

              <div>
                <label className="text-xs font-semibold text-slate-700 block mb-1">Payment Method</label>
                <select
                  value={payMethod}
                  onChange={(e) => setPayMethod(e.target.value)}
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:ring-2 focus:ring-blue-500"
                >
                  <option value="NEFT">NEFT (Electronic Funds Transfer)</option>
                  <option value="RTGS">RTGS (Real-Time Gross Settlement)</option>
                  <option value="IMPS">IMPS (Immediate Payment)</option>
                  <option value="WIRE">WIRE / ACH Transfer</option>
                </select>
              </div>

              <div className="flex justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setSelectedInvoice(null)}
                  className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-semibold text-slate-600 hover:bg-slate-50"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white rounded-lg text-sm font-semibold"
                >
                  Create Instruction
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
