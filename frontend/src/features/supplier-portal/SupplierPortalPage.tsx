import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { Rfq, Quotation, PagedResponse, Supplier, PurchaseOrder } from '@/types';
import { 
  Clock, 
  Send, 
  CheckCircle2, 
  Building2, 
  FileText, 
  AlertCircle,
  Package,
  Check
} from 'lucide-react';

export const SupplierPortalPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [selectedRfq, setSelectedRfq] = useState<Rfq | null>(null);
  const [quotationItems, setQuotationItems] = useState<Record<number, { unitPrice: string; leadTimeDays: string }>>({});

  // 1. Fetch own supplier profile (BR-11)
  const { data: profile } = useQuery<Supplier>({
    queryKey: ['supplier-profile-me'],
    queryFn: async () => {
      const res = await apiClient<{ data: Supplier }>('/suppliers/me');
      return res.data;
    },
  });

  // 2. Fetch RFQs specifically invited to this supplier (BR-11)
  const { data: invitedRfqs, isLoading: rfqsLoading } = useQuery<PagedResponse<Rfq>>({
    queryKey: ['supplier-invited-rfqs'],
    queryFn: async () => {
      const res = await apiClient<{ data: PagedResponse<Rfq> }>('/rfqs/invited');
      return res.data;
    },
  });

  // 3. Fetch own submitted quotations (BR-11)
  const { data: myQuotations } = useQuery<Quotation[]>({
    queryKey: ['my-quotations'],
    queryFn: async () => {
      const res = await apiClient<{ data: Quotation[] }>('/rfqs/quotations/me');
      return res.data;
    },
  });

  // 4. Fetch own Purchase Orders (BR-11)
  const { data: myPosData } = useQuery<{ success: boolean; data: PurchaseOrder[] }>({
    queryKey: ['my-purchase-orders'],
    queryFn: () => apiClient('/purchase-orders/supplier/my-orders'),
  });

  const myOrders = myPosData?.data || [];

  const acknowledgeMutation = useMutation({
    mutationFn: (id: number) => apiClient(`/purchase-orders/supplier/my-orders/${id}/acknowledge`, {
      method: 'PUT',
    }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['my-purchase-orders'] });
    },
  });

  const submitQuoteMutation = useMutation({
    mutationFn: async (payload: { rfqId: number; items: Array<{ rfqItemId: number; unitPrice: number; leadTimeDays: number }> }) => {
      return apiClient('/rfqs/quotations', {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['supplier-invited-rfqs'] });
      queryClient.invalidateQueries({ queryKey: ['my-quotations'] });
      setSelectedRfq(null);
      setQuotationItems({});
    },
  });

  const handleOpenQuoteModal = (rfq: Rfq) => {
    setSelectedRfq(rfq);
    const initialItems: Record<number, { unitPrice: string; leadTimeDays: string }> = {};
    rfq.items.forEach((item) => {
      initialItems[item.id] = { unitPrice: '', leadTimeDays: '7' };
    });
    setQuotationItems(initialItems);
  };

  const handlePriceChange = (rfqItemId: number, value: string) => {
    setQuotationItems((prev) => ({
      ...prev,
      [rfqItemId]: { ...prev[rfqItemId], unitPrice: value },
    }));
  };

  const handleLeadTimeChange = (rfqItemId: number, value: string) => {
    setQuotationItems((prev) => ({
      ...prev,
      [rfqItemId]: { ...prev[rfqItemId], leadTimeDays: value },
    }));
  };

  const calculateTotal = () => {
    if (!selectedRfq) return 0;
    return selectedRfq.items.reduce((acc, item) => {
      const price = parseFloat(quotationItems[item.id]?.unitPrice || '0');
      return acc + price * item.quantity;
    }, 0);
  };

  return (
    <div className="space-y-6">
      {/* Top Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight flex items-center gap-2">
            <Building2 className="w-6 h-6 text-blue-600" />
            Supplier Self-Service Portal
          </h1>
          <p className="text-xs text-slate-500 mt-1">
            Access confidential RFQ invitations, submit bids, track award statuses, and manage compliance (BR-10, BR-11).
          </p>
        </div>

        {profile && (
          <div className="text-right">
            <div className="text-xs font-bold text-slate-800">{profile.companyName}</div>
            <div className="text-[11px] font-mono text-slate-500">Tax ID: {profile.taxId}</div>
            <div className="mt-0.5">
              <span className={`px-2 py-0.5 rounded text-[10px] font-bold ${
                profile.verificationStatus === 'VERIFIED' ? 'bg-emerald-100 text-emerald-800' :
                profile.verificationStatus === 'RESTRICTED' ? 'bg-amber-100 text-amber-800' :
                'bg-slate-100 text-slate-700'
              }`}>
                {profile.verificationStatus}
              </span>
            </div>
          </div>
        )}
      </div>

      {/* Invited RFQs Section */}
      <div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
        <h2 className="text-sm font-bold text-slate-900 flex items-center gap-2">
          <Clock className="w-4 h-4 text-blue-600" />
          Active RFQ Invitations
        </h2>

        <div className="border border-slate-200 rounded-xl overflow-hidden">
          <table className="w-full text-left text-xs text-slate-600">
            <thead className="bg-slate-50 border-b border-slate-200 text-slate-700 font-semibold uppercase">
              <tr>
                <th className="px-4 py-3">RFQ Number</th>
                <th className="px-4 py-3">Submission Deadline (UTC)</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Quote Submitted?</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 font-medium">
              {rfqsLoading ? (
                <tr>
                  <td colSpan={5} className="text-center py-6 text-slate-400">Loading invitations...</td>
                </tr>
              ) : invitedRfqs?.content?.length === 0 ? (
                <tr>
                  <td colSpan={5} className="text-center py-6 text-slate-400">No active RFQ invitations at this time.</td>
                </tr>
              ) : (
                invitedRfqs?.content?.map((rfq) => {
                  const existingQuote = myQuotations?.find((q) => q.rfqId === rfq.id);
                  const isDeadlinePassed = new Date(rfq.deadline) < new Date();

                  return (
                    <tr key={rfq.id} className="hover:bg-slate-50 transition">
                      <td className="px-4 py-3 font-semibold text-slate-900 font-mono">{rfq.rfqNumber}</td>
                      <td className="px-4 py-3">
                        <span className={`font-semibold ${isDeadlinePassed ? 'text-red-600' : 'text-slate-700'}`}>
                          {new Date(rfq.deadline).toLocaleString()} {isDeadlinePassed && '(EXPIRED - BR-10)'}
                        </span>
                      </td>
                      <td className="px-4 py-3">
                        <span className="px-2 py-0.5 rounded text-xs font-semibold bg-slate-100 text-slate-700">
                          {rfq.status}
                        </span>
                      </td>
                      <td className="px-4 py-3">
                        {existingQuote ? (
                          <span className="inline-flex items-center gap-1 font-semibold text-emerald-600">
                            <CheckCircle2 className="w-4 h-4" />
                            Submitted (₹{existingQuote.totalAmount.toLocaleString()})
                          </span>
                        ) : (
                          <span className="text-slate-400">Pending Submission</span>
                        )}
                      </td>
                      <td className="px-4 py-3 text-right">
                        {existingQuote ? (
                          <span className="text-xs font-semibold text-blue-600">
                            Status: {existingQuote.status}
                          </span>
                        ) : isDeadlinePassed ? (
                          <span className="text-xs text-red-500 font-semibold">Closed</span>
                        ) : (
                          <button
                            onClick={() => handleOpenQuoteModal(rfq)}
                            className="px-3 py-1.5 bg-blue-600 hover:bg-blue-700 text-white font-semibold rounded-lg text-xs transition"
                          >
                            Submit Quotation
                          </button>
                        )}
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Submitted Quotation History */}
      <div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
        <h2 className="text-sm font-bold text-slate-900 flex items-center gap-2">
          <FileText className="w-4 h-4 text-blue-600" />
          My Quotation Submissions & Award Outcomes (BR-11)
        </h2>

        <div className="border border-slate-200 rounded-xl overflow-hidden">
          <table className="w-full text-left text-xs text-slate-600">
            <thead className="bg-slate-50 border-b border-slate-200 text-slate-700 font-semibold uppercase">
              <tr>
                <th className="px-4 py-3">Quotation ID</th>
                <th className="px-4 py-3">RFQ Reference</th>
                <th className="px-4 py-3">Submitted At</th>
                <th className="px-4 py-3">Total Amount</th>
                <th className="px-4 py-3">Evaluation Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 font-medium">
              {myQuotations?.length === 0 ? (
                <tr>
                  <td colSpan={5} className="text-center py-6 text-slate-400">No quotation submissions recorded.</td>
                </tr>
              ) : (
                myQuotations?.map((q) => (
                  <tr key={q.id}>
                    <td className="px-4 py-3 font-mono font-semibold text-slate-900">QUOTE-{q.id}</td>
                    <td className="px-4 py-3 font-mono text-blue-600">{q.rfqNumber}</td>
                    <td className="px-4 py-3 text-slate-600">{new Date(q.submittedAt).toLocaleString()}</td>
                    <td className="px-4 py-3 font-mono font-bold text-slate-900">₹{q.totalAmount.toLocaleString()}</td>
                    <td className="px-4 py-3">
                      <span className={`px-2 py-0.5 rounded text-xs font-semibold ${
                        q.status === 'SELECTED' ? 'bg-emerald-100 text-emerald-800' :
                        q.status === 'REJECTED' ? 'bg-rose-100 text-rose-800' :
                        'bg-blue-100 text-blue-800'
                      }`}>
                        {q.status}
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Submit Quotation Modal */}
      {selectedRfq && (
        <div className="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl border border-slate-200 max-w-2xl w-full p-6 shadow-xl space-y-4 max-h-[90vh] overflow-y-auto">
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <div>
                <h2 className="text-base font-bold text-slate-900">Prepare Official Quotation</h2>
                <p className="text-xs text-slate-500 font-mono">RFQ: {selectedRfq.rfqNumber}</p>
              </div>
              <button onClick={() => setSelectedRfq(null)} className="text-slate-400 hover:text-slate-700">✕</button>
            </div>

            <div className="p-3 bg-amber-50 border border-amber-200 rounded-lg text-xs text-amber-800 flex items-center gap-2">
              <AlertCircle className="w-4 h-4 shrink-0 text-amber-600" />
              <span>
                Server UTC Deadline: <span className="font-bold">{new Date(selectedRfq.deadline).toLocaleString()}</span> (BR-10 enforced).
              </span>
            </div>

            <div className="space-y-3">
              {selectedRfq.items.map((item) => {
                const state = quotationItems[item.id] || { unitPrice: '', leadTimeDays: '7' };
                const lineTotal = (parseFloat(state.unitPrice) || 0) * item.quantity;

                return (
                  <div key={item.id} className="p-3 border border-slate-200 rounded-xl space-y-2 text-xs">
                    <div className="flex justify-between items-center">
                      <div>
                        <div className="font-semibold text-slate-900">{item.itemName}</div>
                        <div className="text-slate-500 text-[11px]">{item.categoryName}</div>
                      </div>
                      <div className="text-right">
                        <span className="text-slate-500">Required Qty: </span>
                        <span className="font-bold font-mono text-slate-800">{item.quantity}</span>
                      </div>
                    </div>

                    <div className="grid grid-cols-2 gap-3 pt-2 border-t border-slate-100">
                      <div>
                        <label className="text-slate-600 font-medium block mb-1">Offered Unit Price (₹)</label>
                        <input
                          type="number"
                          placeholder="0.00"
                          value={state.unitPrice}
                          onChange={(e) => handlePriceChange(item.id, e.target.value)}
                          className="w-full px-2.5 py-1.5 border border-slate-200 rounded-lg font-mono"
                        />
                      </div>
                      <div>
                        <label className="text-slate-600 font-medium block mb-1">Delivery Lead Time (Days)</label>
                        <input
                          type="number"
                          placeholder="7"
                          value={state.leadTimeDays}
                          onChange={(e) => handleLeadTimeChange(item.id, e.target.value)}
                          className="w-full px-2.5 py-1.5 border border-slate-200 rounded-lg font-mono"
                        />
                      </div>
                    </div>

                    <div className="text-right text-[11px] font-semibold text-slate-700">
                      Line Total: <span className="font-mono text-blue-600">₹{lineTotal.toLocaleString()}</span>
                    </div>
                  </div>
                );
              })}
            </div>

            <div className="flex items-center justify-between p-3 bg-slate-50 rounded-xl font-bold text-sm">
              <span className="text-slate-700">Grand Total Amount:</span>
              <span className="text-blue-600 font-mono">₹{calculateTotal().toLocaleString()}</span>
            </div>

            <div className="flex items-center justify-end gap-2 pt-3 border-t border-slate-100">
              <button
                onClick={() => setSelectedRfq(null)}
                className="px-3 py-1.5 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-lg"
              >
                Cancel
              </button>
              <button
                onClick={() => {
                  const items = selectedRfq.items.map((i) => ({
                    rfqItemId: i.id,
                    unitPrice: parseFloat(quotationItems[i.id]?.unitPrice || '0'),
                    leadTimeDays: parseInt(quotationItems[i.id]?.leadTimeDays || '7', 10),
                  }));

                  submitQuoteMutation.mutate({
                    rfqId: selectedRfq.id,
                    items,
                  });
                }}
                disabled={calculateTotal() <= 0 || submitQuoteMutation.isPending}
                className="px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white font-semibold text-xs rounded-lg shadow-sm transition disabled:opacity-50 flex items-center gap-1.5"
              >
                <Send className="w-3.5 h-3.5" />
                Submit Binding Quotation
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Supplier's Purchase Orders Section (BR-11) */}
      <div className="bg-white rounded-xl border border-slate-200 shadow-sm p-6 space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center space-x-2">
            <Package className="w-5 h-5 text-blue-600" />
            <h2 className="text-base font-bold text-slate-800">Issued Purchase Orders (BR-11)</h2>
          </div>
          <span className="text-xs text-slate-500">Isolated supplier PO fulfillment tracking</span>
        </div>

        {myOrders.length === 0 ? (
          <div className="p-8 text-center text-xs text-slate-400">
            No purchase orders have been issued to your supplier account yet.
          </div>
        ) : (
          <div className="border border-slate-200 rounded-lg overflow-hidden">
            <table className="w-full text-left text-xs text-slate-700">
              <thead className="bg-slate-50 border-b border-slate-200 font-semibold text-slate-500">
                <tr>
                  <th className="px-4 py-3">PO Number</th>
                  <th className="px-4 py-3">Requisition</th>
                  <th className="px-4 py-3">Destination</th>
                  <th className="px-4 py-3">Amount</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {myOrders.map((order) => (
                  <tr key={order.id} className="hover:bg-slate-50 transition">
                    <td className="px-4 py-3 font-mono font-semibold text-blue-600">{order.poNumber}</td>
                    <td className="px-4 py-3 font-mono">{order.requisitionNumber}</td>
                    <td className="px-4 py-3 text-slate-600">{order.shipToWarehouseName}</td>
                    <td className="px-4 py-3 font-bold text-slate-900">
                      {order.currency} {order.grandTotal?.toLocaleString()}
                    </td>
                    <td className="px-4 py-3">
                      <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-blue-50 text-blue-700 border border-blue-200">
                        {order.status}
                      </span>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <button
                        onClick={() => acknowledgeMutation.mutate(order.id)}
                        disabled={acknowledgeMutation.isPending}
                        className="px-3 py-1 bg-emerald-600 hover:bg-emerald-700 text-white rounded text-[11px] font-semibold transition flex items-center space-x-1 ml-auto"
                      >
                        <Check className="w-3 h-3" />
                        <span>Acknowledge</span>
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};
