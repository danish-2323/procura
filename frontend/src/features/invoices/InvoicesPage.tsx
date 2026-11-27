import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { Invoice, InvoiceStatus, PurchaseOrder } from '@/types';
import {
  Receipt,
  AlertCircle,
  Plus,
  RefreshCw,
  CheckCircle2,
  AlertTriangle,
  CreditCard,
  FileCheck2,
} from 'lucide-react';

export const InvoicesPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [selectedInvoice, setSelectedInvoice] = useState<Invoice | null>(null);
  const [showSubmitModal, setShowSubmitModal] = useState(false);
  const [overrideModalDisc, setOverrideModalDisc] = useState<any | null>(null);
  const [overrideJustification, setOverrideJustification] = useState('');
  const [poIdInput, setPoIdInput] = useState('');
  const [invoiceNumberInput, setInvoiceNumberInput] = useState('');
  const [activePo, setActivePo] = useState<PurchaseOrder | null>(null);
  const [linePriceInputs, setLinePriceInputs] = useState<Record<number, { qty: number; unitPrice: number }>>({});
  const [feedbackMsg, setFeedbackMsg] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // Fetch Invoices
  const { data: invoicesData, isLoading, refetch } = useQuery<{ success: boolean; data: Invoice[] }>({
    queryKey: ['invoices', statusFilter],
    queryFn: () => {
      const endpoint = statusFilter === 'ALL'
        ? '/invoices'
        : `/invoices?status=${statusFilter}`;
      return apiClient(endpoint);
    },
  });

  const invoices = invoicesData?.data || [];

  // Load PO items for invoice creation
  const handleLoadPo = async () => {
    if (!poIdInput) return;
    try {
      const res = await apiClient<{ success: boolean; data: PurchaseOrder }>(`/purchase-orders/${poIdInput}`);
      setActivePo(res.data);
      const initial: Record<number, { qty: number; unitPrice: number }> = {};
      res.data.items.forEach((item) => {
        initial[item.id] = { qty: item.quantity, unitPrice: item.unitPrice };
      });
      setLinePriceInputs(initial);
    } catch (err: any) {
      setFeedbackMsg({ type: 'error', text: err?.message || 'PO not found' });
    }
  };

  // Submit Invoice Mutation (triggers 3-way match)
  const submitInvoiceMutation = useMutation({
    mutationFn: (payload: any) => apiClient<{ success: boolean; data: Invoice }>('/invoices', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['invoices'] });
      setFeedbackMsg({
        type: 'success',
        text: `Invoice ${res.data.invoiceNumber} submitted! Three-way match completed with status: ${res.data.status}`,
      });
      setShowSubmitModal(false);
      setActivePo(null);
      setPoIdInput('');
      setInvoiceNumberInput('');
    },
    onError: (err: any) => {
      setFeedbackMsg({ type: 'error', text: err?.message || 'Invoice submission failed' });
    },
  });

  // Final Approval Mutation (BR-25, BR-26, BR-27)
  const approveMutation = useMutation({
    mutationFn: (id: number) => apiClient<{ success: boolean; data: Invoice }>(`/invoices/${id}/approve`, {
      method: 'PUT',
    }),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['invoices'] });
      setFeedbackMsg({
        type: 'success',
        text: `Invoice ${res.data.invoiceNumber} approved! Financial settlement recorded (COMMIT -> SPEND) and set to READY FOR PAYMENT.`,
      });
      setSelectedInvoice(null);
    },
    onError: (err: any) => {
      setFeedbackMsg({ type: 'error', text: err?.message || 'Invoice approval failed' });
    },
  });

  // Override Discrepancy Mutation (BR-15)
  const overrideMutation = useMutation({
    mutationFn: (discrepancyId: number) => apiClient<{ success: boolean; data: Invoice }>(`/invoices/discrepancies/${discrepancyId}/override`, {
      method: 'PUT',
      body: JSON.stringify({ justification: overrideJustification }),
    }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['invoices'] });
      setFeedbackMsg({ type: 'success', text: 'Discrepancy overridden with finance audit justification.' });
      setOverrideModalDisc(null);
      setOverrideJustification('');
      if (selectedInvoice) {
        apiClient<{ success: boolean; data: Invoice }>(`/invoices/${selectedInvoice.id}`).then((res) => {
          setSelectedInvoice(res.data);
        });
      }
    },
    onError: (err: any) => {
      setFeedbackMsg({ type: 'error', text: err?.message || 'Override failed' });
    },
  });

  const handleSubmitInvoiceForm = (e: React.FormEvent) => {
    e.preventDefault();
    if (!activePo || !invoiceNumberInput) return;

    const items = activePo.items.map((item) => {
      const input = linePriceInputs[item.id] || { qty: item.quantity, unitPrice: item.unitPrice };
      return {
        poItemId: item.id,
        description: item.name,
        quantity: Number(input.qty),
        unitPrice: Number(input.unitPrice),
        taxRate: 18.0,
      };
    });

    submitInvoiceMutation.mutate({
      invoiceNumber: invoiceNumberInput.trim(),
      supplierId: activePo.supplierId,
      purchaseOrderId: activePo.id,
      currency: activePo.currency,
      items,
    });
  };

  const getStatusBadge = (status: InvoiceStatus) => {
    switch (status) {
      case 'UPLOADED':
      case 'EXTRACTED':
      case 'MATCHING':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-slate-100 text-slate-700 border border-slate-300">{status}</span>;
      case 'MATCHED':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-emerald-100 text-emerald-800 border border-emerald-200">MATCHED</span>;
      case 'DISCREPANCY':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-rose-100 text-rose-800 border border-rose-200">DISCREPANCY</span>;
      case 'APPROVED':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-blue-100 text-blue-800 border border-blue-200">APPROVED</span>;
      case 'READY_FOR_PAYMENT':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-purple-100 text-purple-800 border border-purple-200 font-bold">READY FOR PAYMENT</span>;
    }
  };

  // KPIs
  const totalCount = invoices.length;
  const matchedCount = invoices.filter((i) => i.status === 'MATCHED').length;
  const discCount = invoices.filter((i) => i.status === 'DISCREPANCY').length;
  const readyForPayCount = invoices.filter((i) => i.status === 'READY_FOR_PAYMENT').length;

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-xl font-bold text-slate-800">Invoices, 3-Way Matching & Accounts Payable</h2>
          <p className="text-sm text-slate-500">Automate matching between POs, Goods Receipts, and Invoices with discrepancy dispute resolution (BR-14, BR-15, BR-25)</p>
        </div>
        <div className="flex items-center space-x-3">
          <button
            onClick={() => refetch()}
            className="p-2 text-slate-600 hover:text-slate-900 border border-slate-300 rounded-lg hover:bg-slate-50 transition"
            title="Refresh"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
          <button
            onClick={() => setShowSubmitModal(true)}
            className="flex items-center space-x-2 px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white text-sm font-semibold rounded-lg shadow-sm transition"
          >
            <Plus className="w-4 h-4" />
            <span>Enter Supplier Invoice</span>
          </button>
        </div>
      </div>

      {feedbackMsg && (
        <div
          className={`p-4 rounded-lg flex items-center justify-between text-sm ${
            feedbackMsg.type === 'success'
              ? 'bg-emerald-50 text-emerald-800 border border-emerald-200'
              : 'bg-rose-50 text-rose-800 border border-rose-200'
          }`}
        >
          <span>{feedbackMsg.text}</span>
          <button onClick={() => setFeedbackMsg(null)} className="text-xs font-bold underline">
            Dismiss
          </button>
        </div>
      )}

      {/* KPI Cards */}
      <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
        <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm flex items-center space-x-3">
          <div className="p-2.5 bg-slate-100 text-slate-700 rounded-lg">
            <Receipt className="w-5 h-5" />
          </div>
          <div>
            <span className="text-[11px] uppercase font-bold text-slate-400">Total Invoices</span>
            <div className="text-xl font-bold text-slate-800">{totalCount}</div>
          </div>
        </div>

        <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm flex items-center space-x-3">
          <div className="p-2.5 bg-emerald-50 text-emerald-600 rounded-lg">
            <CheckCircle2 className="w-5 h-5" />
          </div>
          <div>
            <span className="text-[11px] uppercase font-bold text-emerald-600">Matched (2% Tol)</span>
            <div className="text-xl font-bold text-slate-800">{matchedCount}</div>
          </div>
        </div>

        <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm flex items-center space-x-3">
          <div className="p-2.5 bg-rose-50 text-rose-600 rounded-lg">
            <AlertTriangle className="w-5 h-5" />
          </div>
          <div>
            <span className="text-[11px] uppercase font-bold text-rose-600">Discrepancies</span>
            <div className="text-xl font-bold text-slate-800">{discCount}</div>
          </div>
        </div>

        <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm flex items-center space-x-3">
          <div className="p-2.5 bg-purple-50 text-purple-600 rounded-lg">
            <CreditCard className="w-5 h-5" />
          </div>
          <div>
            <span className="text-[11px] uppercase font-bold text-purple-600">Ready for AP</span>
            <div className="text-xl font-bold text-slate-800">{readyForPayCount}</div>
          </div>
        </div>
      </div>

      {/* Filter Tabs */}
      <div className="flex border-b border-slate-200 space-x-4 text-sm font-medium text-slate-600">
        {['ALL', 'MATCHED', 'DISCREPANCY', 'READY_FOR_PAYMENT'].map((st) => (
          <button
            key={st}
            onClick={() => setStatusFilter(st)}
            className={`pb-3 transition ${
              statusFilter === st
                ? 'border-b-2 border-blue-600 text-blue-600 font-semibold'
                : 'hover:text-slate-900'
            }`}
          >
            {st}
          </button>
        ))}
      </div>

      {/* Invoices Table */}
      <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
        {isLoading ? (
          <div className="p-8 text-center text-slate-500 text-sm">Loading invoices...</div>
        ) : invoices.length === 0 ? (
          <div className="p-12 text-center space-y-3">
            <Receipt className="w-12 h-12 text-slate-300 mx-auto" />
            <h3 className="text-base font-semibold text-slate-700">No Invoices Found</h3>
            <p className="text-sm text-slate-500">Submit a supplier invoice against an active purchase order.</p>
          </div>
        ) : (
          <table className="w-full text-left text-sm text-slate-700">
            <thead className="bg-slate-50 border-b border-slate-200 text-xs uppercase text-slate-500 font-semibold">
              <tr>
                <th className="px-6 py-3.5">Invoice #</th>
                <th className="px-6 py-3.5">Supplier</th>
                <th className="px-6 py-3.5">PO Number</th>
                <th className="px-6 py-3.5">Total Amount</th>
                <th className="px-6 py-3.5">Matching Status</th>
                <th className="px-6 py-3.5">Discrepancies</th>
                <th className="px-6 py-3.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {invoices.map((inv) => (
                <tr key={inv.id} className="hover:bg-slate-50/70 transition">
                  <td className="px-6 py-4 font-mono font-bold text-blue-600">{inv.invoiceNumber}</td>
                  <td className="px-6 py-4 font-medium text-slate-900">{inv.supplierCompanyName}</td>
                  <td className="px-6 py-4 font-mono text-xs text-slate-600">{inv.poNumber}</td>
                  <td className="px-6 py-4 font-bold text-slate-900">
                    {inv.currency} {inv.total?.toLocaleString()}
                  </td>
                  <td className="px-6 py-4">{getStatusBadge(inv.status)}</td>
                  <td className="px-6 py-4">
                    {inv.discrepancies.length > 0 ? (
                      <span className="text-xs font-semibold text-rose-600 flex items-center space-x-1">
                        <AlertTriangle className="w-3.5 h-3.5" />
                        <span>{inv.discrepancies.filter((d) => !d.isResolved).length} open issue(s)</span>
                      </span>
                    ) : (
                      <span className="text-xs font-semibold text-emerald-600 flex items-center space-x-1">
                        <CheckCircle2 className="w-3.5 h-3.5" />
                        <span>0 issues</span>
                      </span>
                    )}
                  </td>
                  <td className="px-6 py-4 text-right">
                    <button
                      onClick={() => setSelectedInvoice(inv)}
                      className="px-3 py-1.5 text-xs font-semibold text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-md transition"
                    >
                      3-Way Matrix & Review
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {/* 3-Way Matching Matrix & Discrepancy Override Modal */}
      {selectedInvoice && (
        <div className="fixed inset-0 bg-slate-900/40 backdrop-blur-sm flex items-center justify-center p-4 z-50">
          <div className="bg-white rounded-xl shadow-xl max-w-4xl w-full border border-slate-200 overflow-hidden">
            <div className="p-6 border-b border-slate-200 flex items-center justify-between">
              <div>
                <h3 className="text-lg font-bold text-slate-900 flex items-center space-x-2">
                  <span>3-Way Match Matrix: {selectedInvoice.invoiceNumber}</span>
                </h3>
                <p className="text-xs text-slate-500">
                  Supplier: {selectedInvoice.supplierCompanyName} | Matched Against PO: {selectedInvoice.poNumber}
                </p>
              </div>
              <div>{getStatusBadge(selectedInvoice.status)}</div>
            </div>

            <div className="p-6 space-y-6 max-h-[65vh] overflow-y-auto">
              {/* Summary Cards */}
              <div className="grid grid-cols-3 gap-4 text-xs bg-slate-50 p-4 rounded-lg">
                <div>
                  <span className="text-slate-400 block font-semibold uppercase">Total Invoiced</span>
                  <span className="text-base font-bold text-slate-900">
                    {selectedInvoice.currency} {selectedInvoice.total?.toLocaleString()}
                  </span>
                </div>
                <div>
                  <span className="text-slate-400 block font-semibold uppercase">Invoice Subtotal</span>
                  <span className="text-sm font-semibold text-slate-700">
                    {selectedInvoice.currency} {selectedInvoice.subtotal?.toLocaleString()}
                  </span>
                </div>
                <div>
                  <span className="text-slate-400 block font-semibold uppercase">Tax Amount (18%)</span>
                  <span className="text-sm font-semibold text-slate-700">
                    {selectedInvoice.currency} {selectedInvoice.tax?.toLocaleString()}
                  </span>
                </div>
              </div>

              {/* Line Item Comparison Matrix (PO vs GR vs Invoice) */}
              <div>
                <h4 className="text-xs font-bold uppercase text-slate-500 mb-2">Line-by-Line 3-Way Verification</h4>
                <div className="border border-slate-200 rounded-lg overflow-hidden">
                  <table className="w-full text-left text-xs text-slate-700">
                    <thead className="bg-slate-50 border-b border-slate-200 font-semibold">
                      <tr>
                        <th className="px-3 py-2">Item Description</th>
                        <th className="px-3 py-2 text-right">Invoiced Qty</th>
                        <th className="px-3 py-2 text-right">Invoiced Price</th>
                        <th className="px-3 py-2 text-right">Line Total</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {selectedInvoice.items.map((item) => (
                        <tr key={item.id}>
                          <td className="px-3 py-2 font-medium">{item.description}</td>
                          <td className="px-3 py-2 text-right font-mono">{item.quantity}</td>
                          <td className="px-3 py-2 text-right font-mono">₹{item.unitPrice?.toLocaleString()}</td>
                          <td className="px-3 py-2 text-right font-bold text-slate-900 font-mono">₹{item.lineTotal?.toLocaleString()}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>

              {/* Discrepancies List & Finance Override Controls (BR-15) */}
              {selectedInvoice.discrepancies.length > 0 && (
                <div className="space-y-3">
                  <h4 className="text-xs font-bold uppercase text-rose-600 flex items-center space-x-1">
                    <AlertTriangle className="w-4 h-4" />
                    <span>Discrepancies & Finance Dispute Log (BR-15)</span>
                  </h4>
                  <div className="space-y-2">
                    {selectedInvoice.discrepancies.map((disc) => (
                      <div
                        key={disc.id}
                        className={`p-3.5 rounded-lg border text-xs flex items-start justify-between ${
                          disc.isResolved
                            ? 'bg-emerald-50/50 border-emerald-200'
                            : 'bg-rose-50/70 border-rose-200'
                        }`}
                      >
                        <div className="space-y-1 max-w-xl">
                          <div className="flex items-center space-x-2">
                            <span className="font-bold text-rose-800 uppercase">{disc.discrepancyType}</span>
                            {disc.isResolved ? (
                              <span className="px-2 py-0.5 rounded text-[10px] bg-emerald-100 text-emerald-800 font-bold border border-emerald-200">
                                RESOLVED BY FINANCE
                              </span>
                            ) : (
                              <span className="px-2 py-0.5 rounded text-[10px] bg-rose-200 text-rose-800 font-bold">
                                UNRESOLVED
                              </span>
                            )}
                          </div>
                          <p className="text-slate-700">{disc.reason}</p>
                          <div className="text-[11px] text-slate-500 font-mono">
                            Expected: {disc.expectedValue} | Actual: {disc.actualValue}
                          </div>
                          {disc.isResolved && (
                            <div className="p-2 bg-white/80 rounded border border-emerald-200 text-emerald-900 mt-1 italic">
                              Justification: &quot;{disc.resolutionJustification}&quot; — {disc.resolvedByName} ({new Date(disc.resolvedAt || '').toLocaleString()})
                            </div>
                          )}
                        </div>

                        {!disc.isResolved && (
                          <button
                            onClick={() => setOverrideModalDisc(disc)}
                            className="px-3 py-1.5 bg-rose-600 hover:bg-rose-700 text-white rounded text-xs font-semibold shadow-sm transition shrink-0"
                          >
                            Finance Override
                          </button>
                        )}
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>

            <div className="p-4 bg-slate-50 border-t border-slate-200 flex items-center justify-between">
              <button
                onClick={() => setSelectedInvoice(null)}
                className="px-4 py-2 text-sm text-slate-600 hover:text-slate-800 font-semibold transition"
              >
                Close
              </button>

              <div className="flex space-x-3">
                {selectedInvoice.status === 'MATCHED' && (
                  <button
                    onClick={() => approveMutation.mutate(selectedInvoice.id)}
                    disabled={approveMutation.isPending}
                    className="px-4 py-2 bg-emerald-600 hover:bg-emerald-700 text-white text-sm font-semibold rounded-lg shadow-sm transition flex items-center space-x-1.5"
                  >
                    <FileCheck2 className="w-4 h-4" />
                    <span>Approve & Transition COMMIT $\rightarrow$ SPEND</span>
                  </button>
                )}
                {selectedInvoice.status === 'DISCREPANCY' && (
                  <div className="text-xs text-rose-600 font-semibold flex items-center space-x-1">
                    <AlertCircle className="w-4 h-4" />
                    <span>Approval blocked until all discrepancies are resolved by Finance (BR-15)</span>
                  </div>
                )}
                {selectedInvoice.status === 'READY_FOR_PAYMENT' && (
                  <span className="px-3 py-1.5 bg-purple-100 text-purple-800 text-xs font-bold rounded-lg border border-purple-200">
                    Accounts Payable: Queued for Disbursement
                  </span>
                )}
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Finance Override Justification Modal */}
      {overrideModalDisc && (
        <div className="fixed inset-0 bg-slate-900/50 backdrop-blur-sm flex items-center justify-center p-4 z-50">
          <div className="bg-white rounded-xl shadow-xl max-w-md w-full border border-slate-200 overflow-hidden">
            <div className="p-5 border-b border-slate-200">
              <h3 className="text-base font-bold text-slate-900">Finance Discrepancy Override</h3>
              <p className="text-xs text-slate-500">Provide mandatory audited business justification to resolve this discrepancy (BR-15)</p>
            </div>
            <div className="p-5 space-y-4">
              <div className="p-3 bg-amber-50 rounded-lg text-xs text-amber-900 border border-amber-200">
                <strong>{overrideModalDisc.discrepancyType}:</strong> {overrideModalDisc.reason}
              </div>

              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">
                  Audit Justification <span className="text-rose-500">*</span>
                </label>
                <textarea
                  rows={3}
                  required
                  value={overrideJustification}
                  onChange={(e) => setOverrideJustification(e.target.value)}
                  placeholder="e.g. Approved price difference per contract amendment #4"
                  className="w-full px-3 py-2 text-xs border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500"
                />
              </div>

              <div className="pt-2 flex justify-end space-x-3">
                <button
                  onClick={() => setOverrideModalDisc(null)}
                  className="px-3 py-1.5 text-xs text-slate-600 font-semibold"
                >
                  Cancel
                </button>
                <button
                  onClick={() => overrideMutation.mutate(overrideModalDisc.id)}
                  disabled={!overrideJustification.trim() || overrideMutation.isPending}
                  className="px-4 py-2 bg-rose-600 hover:bg-rose-700 text-white rounded text-xs font-semibold shadow-sm transition disabled:opacity-50"
                >
                  {overrideMutation.isPending ? 'Submitting...' : 'Confirm Audited Override'}
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Submit Invoice Modal */}
      {showSubmitModal && (
        <div className="fixed inset-0 bg-slate-900/40 backdrop-blur-sm flex items-center justify-center p-4 z-50">
          <div className="bg-white rounded-xl shadow-xl max-w-xl w-full border border-slate-200 overflow-hidden">
            <div className="p-5 border-b border-slate-200">
              <h3 className="text-base font-bold text-slate-900">Submit Supplier Invoice</h3>
              <p className="text-xs text-slate-500">Enter invoice details for automated 3-way matching against confirmed PO</p>
            </div>

            <form onSubmit={handleSubmitInvoiceForm} className="p-5 space-y-4">
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">Confirmed PO ID</label>
                  <div className="flex space-x-2">
                    <input
                      type="number"
                      required
                      value={poIdInput}
                      onChange={(e) => setPoIdInput(e.target.value)}
                      placeholder="e.g. 1"
                      className="w-full px-3 py-2 text-xs border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500"
                    />
                    <button
                      type="button"
                      onClick={handleLoadPo}
                      className="px-3 py-2 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-lg text-xs font-semibold shrink-0"
                    >
                      Load PO
                    </button>
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">Supplier Invoice # (BR-14)</label>
                  <input
                    type="text"
                    required
                    value={invoiceNumberInput}
                    onChange={(e) => setInvoiceNumberInput(e.target.value)}
                    placeholder="e.g. INV-DELL-9001"
                    className="w-full px-3 py-2 text-xs border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500"
                  />
                </div>
              </div>

              {activePo && (
                <div className="space-y-3">
                  <div className="p-2.5 bg-blue-50 border border-blue-200 rounded text-xs text-blue-900">
                    PO: <strong>{activePo.poNumber}</strong> | Supplier: <strong>{activePo.supplierCompanyName}</strong>
                  </div>

                  <div className="space-y-2">
                    <h4 className="text-[11px] uppercase font-bold text-slate-500">Invoice Items</h4>
                    {activePo.items.map((item) => {
                      const input = linePriceInputs[item.id] || { qty: item.quantity, unitPrice: item.unitPrice };
                      return (
                        <div key={item.id} className="p-2.5 border border-slate-200 rounded-lg bg-slate-50/50 flex items-center justify-between text-xs">
                          <span className="font-semibold text-slate-800">{item.name}</span>
                          <div className="flex items-center space-x-2">
                            <div>
                              <span className="text-[10px] text-slate-400 block">Qty</span>
                              <input
                                type="number"
                                min="1"
                                value={input.qty}
                                onChange={(e) => setLinePriceInputs({
                                  ...linePriceInputs,
                                  [item.id]: { ...input, qty: Number(e.target.value) },
                                })}
                                className="w-16 px-2 py-1 border border-slate-300 rounded font-mono text-center"
                              />
                            </div>
                            <div>
                              <span className="text-[10px] text-slate-400 block">Unit Price (₹)</span>
                              <input
                                type="number"
                                value={input.unitPrice}
                                onChange={(e) => setLinePriceInputs({
                                  ...linePriceInputs,
                                  [item.id]: { ...input, unitPrice: Number(e.target.value) },
                                })}
                                className="w-24 px-2 py-1 border border-slate-300 rounded font-mono text-right"
                              />
                            </div>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                </div>
              )}

              <div className="pt-2 flex justify-end space-x-3 border-t border-slate-200">
                <button
                  type="button"
                  onClick={() => setShowSubmitModal(false)}
                  className="px-4 py-2 text-sm text-slate-600 font-semibold"
                >
                  Cancel
                </button>
                {activePo && (
                  <button
                    type="submit"
                    disabled={submitInvoiceMutation.isPending}
                    className="px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white text-sm font-semibold rounded-lg shadow-sm transition"
                  >
                    {submitInvoiceMutation.isPending ? 'Verifying...' : 'Submit & Execute 3-Way Match'}
                  </button>
                )}
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
