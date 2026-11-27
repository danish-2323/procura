import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { GoodsReceipt, PurchaseOrder } from '@/types';
import {
  Truck,
  Plus,
  RefreshCw,
} from 'lucide-react';

export const ReceivingPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [selectedReceipt, setSelectedReceipt] = useState<GoodsReceipt | null>(null);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [poIdInput, setPoIdInput] = useState('');
  const [activePo, setActivePo] = useState<PurchaseOrder | null>(null);
  const [lineInputs, setLineInputs] = useState<Record<number, { accepted: number; damaged: number; missing: number; remarks: string }>>({});
  const [feedbackMsg, setFeedbackMsg] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // Fetch Goods Receipts
  const { data: receiptsData, isLoading, refetch } = useQuery<{ success: boolean; data: GoodsReceipt[] }>({
    queryKey: ['goods-receipts'],
    queryFn: () => apiClient('/receiving'),
  });

  const receipts = receiptsData?.data || [];

  // Fetch PO for receipt creation
  const handleLoadPo = async () => {
    if (!poIdInput) return;
    try {
      const res = await apiClient<{ success: boolean; data: PurchaseOrder }>(`/purchase-orders/${poIdInput}`);
      setActivePo(res.data);
      const initial: Record<number, { accepted: number; damaged: number; missing: number; remarks: string }> = {};
      res.data.items.forEach((item) => {
        initial[item.id] = { accepted: item.quantity, damaged: 0, missing: 0, remarks: '' };
      });
      setLineInputs(initial);
    } catch (err: any) {
      setFeedbackMsg({ type: 'error', text: err?.message || 'PO not found' });
    }
  };

  // Create Goods Receipt Mutation (BR-13, BR-29)
  const createReceiptMutation = useMutation({
    mutationFn: (payload: any) => apiClient<{ success: boolean; data: GoodsReceipt }>('/receiving', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['goods-receipts'] });
      queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
      queryClient.invalidateQueries({ queryKey: ['inventory'] });
      setFeedbackMsg({ type: 'success', text: `Goods Receipt ${res.data.receiptNumber} recorded! Inventory updated (BR-29).` });
      setShowCreateModal(false);
      setActivePo(null);
      setPoIdInput('');
    },
    onError: (err: any) => {
      setFeedbackMsg({ type: 'error', text: err?.message || 'Failed to record Goods Receipt' });
    },
  });

  const handleSubmitReceipt = (e: React.FormEvent) => {
    e.preventDefault();
    if (!activePo) return;

    const items = activePo.items.map((item) => {
      const input = lineInputs[item.id] || { accepted: 0, damaged: 0, missing: 0, remarks: '' };
      return {
        poItemId: item.id,
        acceptedQty: Number(input.accepted),
        damagedQty: Number(input.damaged),
        missingQty: Number(input.missing),
        remarks: input.remarks,
      };
    });

    createReceiptMutation.mutate({
      purchaseOrderId: activePo.id,
      warehouseId: activePo.shipToWarehouseId,
      items,
    });
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-xl font-bold text-slate-800">Goods Receiving & Inspection</h2>
          <p className="text-sm text-slate-500">Record intake, inspect line quantities, and enforce quarantine segregation (BR-13, BR-29)</p>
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
            onClick={() => setShowCreateModal(true)}
            className="flex items-center space-x-2 px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white text-sm font-semibold rounded-lg shadow-sm transition"
          >
            <Plus className="w-4 h-4" />
            <span>Create Goods Receipt</span>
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

      {/* Receipts Table */}
      <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
        {isLoading ? (
          <div className="p-8 text-center text-slate-500 text-sm">Loading goods receipts...</div>
        ) : receipts.length === 0 ? (
          <div className="p-12 text-center space-y-3">
            <Truck className="w-12 h-12 text-slate-300 mx-auto" />
            <h3 className="text-base font-semibold text-slate-700">No Goods Receipts Found</h3>
            <p className="text-sm text-slate-500">Record an intake against a confirmed Purchase Order.</p>
          </div>
        ) : (
          <table className="w-full text-left text-sm text-slate-700">
            <thead className="bg-slate-50 border-b border-slate-200 text-xs uppercase text-slate-500 font-semibold">
              <tr>
                <th className="px-6 py-3.5">Receipt Number</th>
                <th className="px-6 py-3.5">PO Number</th>
                <th className="px-6 py-3.5">Warehouse</th>
                <th className="px-6 py-3.5">Received By</th>
                <th className="px-6 py-3.5">Items Breakdown</th>
                <th className="px-6 py-3.5">Date</th>
                <th className="px-6 py-3.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {receipts.map((gr) => {
                const totalAccepted = gr.items.reduce((s, i) => s + (i.acceptedQty || 0), 0);
                const totalDamaged = gr.items.reduce((s, i) => s + (i.damagedQty || 0), 0);
                const totalMissing = gr.items.reduce((s, i) => s + (i.missingQty || 0), 0);

                return (
                  <tr key={gr.id} className="hover:bg-slate-50/70 transition">
                    <td className="px-6 py-4 font-mono font-semibold text-blue-600">{gr.receiptNumber}</td>
                    <td className="px-6 py-4 font-mono font-medium text-slate-800">{gr.poNumber}</td>
                    <td className="px-6 py-4 text-slate-600">{gr.warehouseName}</td>
                    <td className="px-6 py-4 text-slate-600">{gr.receivedByName}</td>
                    <td className="px-6 py-4">
                      <div className="flex items-center space-x-2 text-xs">
                        <span className="px-2 py-0.5 rounded bg-emerald-50 text-emerald-700 font-semibold border border-emerald-200">
                          {totalAccepted} Accepted
                        </span>
                        {totalDamaged > 0 && (
                          <span className="px-2 py-0.5 rounded bg-amber-50 text-amber-700 font-semibold border border-amber-200">
                            {totalDamaged} Damaged
                          </span>
                        )}
                        {totalMissing > 0 && (
                          <span className="px-2 py-0.5 rounded bg-rose-50 text-rose-700 font-semibold border border-rose-200">
                            {totalMissing} Short
                          </span>
                        )}
                      </div>
                    </td>
                    <td className="px-6 py-4 text-xs text-slate-500">
                      {new Date(gr.receivedAt).toLocaleString()}
                    </td>
                    <td className="px-6 py-4 text-right">
                      <button
                        onClick={() => setSelectedReceipt(gr)}
                        className="px-3 py-1.5 text-xs font-semibold text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-md transition"
                      >
                        Inspection Details
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </div>

      {/* Goods Receipt Detail Modal */}
      {selectedReceipt && (
        <div className="fixed inset-0 bg-slate-900/40 backdrop-blur-sm flex items-center justify-center p-4 z-50">
          <div className="bg-white rounded-xl shadow-xl max-w-xl w-full border border-slate-200 overflow-hidden">
            <div className="p-6 border-b border-slate-200 flex items-center justify-between">
              <div>
                <h3 className="text-lg font-bold text-slate-900">{selectedReceipt.receiptNumber}</h3>
                <p className="text-xs text-slate-500">PO: {selectedReceipt.poNumber} | Warehouse: {selectedReceipt.warehouseName}</p>
              </div>
              <span className="text-xs px-2.5 py-1 rounded-full bg-blue-50 text-blue-700 font-semibold border border-blue-200">
                Logged by {selectedReceipt.receivedByName}
              </span>
            </div>

            <div className="p-6 space-y-4 max-h-[60vh] overflow-y-auto">
              <h4 className="text-xs font-bold uppercase text-slate-500">Line Inspection Breakdown</h4>
              <div className="border border-slate-200 rounded-lg overflow-hidden">
                <table className="w-full text-left text-xs text-slate-700">
                  <thead className="bg-slate-50 border-b border-slate-200 font-semibold">
                    <tr>
                      <th className="px-3 py-2">Item</th>
                      <th className="px-3 py-2 text-right">Accepted</th>
                      <th className="px-3 py-2 text-right">Damaged (Quarantine)</th>
                      <th className="px-3 py-2 text-right">Short</th>
                      <th className="px-3 py-2">Remarks</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {selectedReceipt.items.map((item) => (
                      <tr key={item.id}>
                        <td className="px-3 py-2 font-medium">{item.poItemName}</td>
                        <td className="px-3 py-2 text-right font-semibold text-emerald-600">{item.acceptedQty}</td>
                        <td className="px-3 py-2 text-right font-semibold text-amber-600">{item.damagedQty}</td>
                        <td className="px-3 py-2 text-right font-semibold text-rose-600">{item.missingQty}</td>
                        <td className="px-3 py-2 text-slate-500 italic">{item.remarks || '—'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            <div className="p-4 bg-slate-50 border-t border-slate-200 flex justify-end">
              <button
                onClick={() => setSelectedReceipt(null)}
                className="px-4 py-2 text-sm text-slate-700 bg-white border border-slate-300 hover:bg-slate-50 font-semibold rounded-lg transition"
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Create Goods Receipt Modal */}
      {showCreateModal && (
        <div className="fixed inset-0 bg-slate-900/40 backdrop-blur-sm flex items-center justify-center p-4 z-50">
          <div className="bg-white rounded-xl shadow-xl max-w-2xl w-full border border-slate-200 overflow-hidden">
            <div className="p-5 border-b border-slate-200">
              <h3 className="text-base font-bold text-slate-900">Record Goods Receipt & Inspection</h3>
              <p className="text-xs text-slate-500">Only CONFIRMED Purchase Orders are eligible for receiving (BR-13, BR-29)</p>
            </div>

            <form onSubmit={handleSubmitReceipt} className="p-5 space-y-4">
              {!activePo ? (
                <div className="flex items-center space-x-3">
                  <input
                    type="number"
                    value={poIdInput}
                    onChange={(e) => setPoIdInput(e.target.value)}
                    placeholder="Enter Confirmed PO ID (e.g. 1)"
                    className="flex-1 px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500"
                  />
                  <button
                    type="button"
                    onClick={handleLoadPo}
                    className="px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white text-sm font-semibold rounded-lg shadow-sm transition"
                  >
                    Load PO Items
                  </button>
                </div>
              ) : (
                <div className="space-y-4">
                  <div className="p-3 bg-blue-50 border border-blue-200 rounded-lg flex items-center justify-between text-xs text-blue-900">
                    <div>
                      <strong>PO:</strong> {activePo.poNumber} | <strong>Supplier:</strong> {activePo.supplierCompanyName}
                    </div>
                    <button
                      type="button"
                      onClick={() => setActivePo(null)}
                      className="text-xs font-bold text-blue-700 underline"
                    >
                      Change PO
                    </button>
                  </div>

                  <div className="space-y-3">
                    <h4 className="text-xs font-bold uppercase text-slate-500">Inspect & Classify Delivered Items</h4>
                    {activePo.items.map((item) => {
                      const input = lineInputs[item.id] || { accepted: item.quantity, damaged: 0, missing: 0, remarks: '' };
                      return (
                        <div key={item.id} className="p-3 border border-slate-200 rounded-lg bg-slate-50/50 space-y-2">
                          <div className="flex items-center justify-between text-xs font-semibold text-slate-800">
                            <span>{item.name}</span>
                            <span className="text-slate-500">Ordered: {item.quantity} units</span>
                          </div>

                          <div className="grid grid-cols-4 gap-2 text-xs">
                            <div>
                              <label className="block text-[10px] uppercase font-bold text-emerald-700 mb-0.5">Accepted</label>
                              <input
                                type="number"
                                min="0"
                                max={item.quantity}
                                value={input.accepted}
                                onChange={(e) => setLineInputs({
                                  ...lineInputs,
                                  [item.id]: { ...input, accepted: Number(e.target.value) },
                                })}
                                className="w-full px-2 py-1.5 border border-slate-300 rounded text-center font-bold text-emerald-700"
                              />
                            </div>
                            <div>
                              <label className="block text-[10px] uppercase font-bold text-amber-700 mb-0.5">Damaged (Hold)</label>
                              <input
                                type="number"
                                min="0"
                                max={item.quantity}
                                value={input.damaged}
                                onChange={(e) => setLineInputs({
                                  ...lineInputs,
                                  [item.id]: { ...input, damaged: Number(e.target.value) },
                                })}
                                className="w-full px-2 py-1.5 border border-slate-300 rounded text-center font-bold text-amber-700"
                              />
                            </div>
                            <div>
                              <label className="block text-[10px] uppercase font-bold text-rose-700 mb-0.5">Short / Missing</label>
                              <input
                                type="number"
                                min="0"
                                max={item.quantity}
                                value={input.missing}
                                onChange={(e) => setLineInputs({
                                  ...lineInputs,
                                  [item.id]: { ...input, missing: Number(e.target.value) },
                                })}
                                className="w-full px-2 py-1.5 border border-slate-300 rounded text-center font-bold text-rose-700"
                              />
                            </div>
                            <div>
                              <label className="block text-[10px] uppercase font-bold text-slate-500 mb-0.5">Remarks</label>
                              <input
                                type="text"
                                placeholder="Inspection note"
                                value={input.remarks}
                                onChange={(e) => setLineInputs({
                                  ...lineInputs,
                                  [item.id]: { ...input, remarks: e.target.value },
                                })}
                                className="w-full px-2 py-1.5 border border-slate-300 rounded text-xs"
                              />
                            </div>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                </div>
              )}

              <div className="pt-2 flex items-center justify-end space-x-3 border-t border-slate-200">
                <button
                  type="button"
                  onClick={() => setShowCreateModal(false)}
                  className="px-4 py-2 text-sm text-slate-600 hover:text-slate-800 font-semibold transition"
                >
                  Cancel
                </button>
                {activePo && (
                  <button
                    type="submit"
                    disabled={createReceiptMutation.isPending}
                    className="px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white text-sm font-semibold rounded-lg shadow-sm transition"
                  >
                    {createReceiptMutation.isPending ? 'Recording Intake...' : 'Submit Goods Receipt'}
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
