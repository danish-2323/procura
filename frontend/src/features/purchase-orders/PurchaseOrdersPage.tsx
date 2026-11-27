import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { PurchaseOrder, PurchaseOrderStatus } from '@/types';
import {
  Package,
  AlertCircle,
  Plus,
  RefreshCw,
} from 'lucide-react';

export const PurchaseOrdersPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [selectedPo, setSelectedPo] = useState<PurchaseOrder | null>(null);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [reqIdInput, setReqIdInput] = useState('');
  const [supplierIdInput, setSupplierIdInput] = useState('');
  const [warehouseIdInput, setWarehouseIdInput] = useState('1');
  const [feedbackMsg, setFeedbackMsg] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // Fetch POs
  const { data: posData, isLoading, refetch } = useQuery<{ success: boolean; data: PurchaseOrder[] }>({
    queryKey: ['purchase-orders', statusFilter],
    queryFn: () => {
      const endpoint = statusFilter === 'ALL'
        ? '/purchase-orders'
        : `/purchase-orders?status=${statusFilter}`;
      return apiClient(endpoint);
    },
  });

  const orders = posData?.data || [];

  // Confirm PO Mutation (BR-22)
  const confirmMutation = useMutation({
    mutationFn: (id: number) => apiClient<{ success: boolean; data: PurchaseOrder }>(`/purchase-orders/${id}/confirm`, {
      method: 'PUT',
    }),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
      setFeedbackMsg({ type: 'success', text: `Purchase Order ${res.data.poNumber} confirmed! Budget committed.` });
      setSelectedPo(null);
    },
    onError: (err: any) => {
      setFeedbackMsg({ type: 'error', text: err?.message || 'Failed to confirm Purchase Order' });
    },
  });

  // Cancel PO Mutation (BR-24)
  const cancelMutation = useMutation({
    mutationFn: (id: number) => apiClient<{ success: boolean; data: PurchaseOrder }>(`/purchase-orders/${id}/cancel?reason=Cancelled+by+user`, {
      method: 'PUT',
    }),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
      setFeedbackMsg({ type: 'success', text: `Purchase Order ${res.data.poNumber} cancelled. Budget uncommitted.` });
      setSelectedPo(null);
    },
    onError: (err: any) => {
      setFeedbackMsg({ type: 'error', text: err?.message || 'Failed to cancel Purchase Order' });
    },
  });

  // Create PO Mutation
  const createMutation = useMutation({
    mutationFn: (payload: any) => apiClient<{ success: boolean; data: PurchaseOrder }>('/purchase-orders', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
      setFeedbackMsg({ type: 'success', text: `Purchase Order ${res.data.poNumber} generated successfully in DRAFT.` });
      setShowCreateModal(false);
      setReqIdInput('');
      setSupplierIdInput('');
    },
    onError: (err: any) => {
      setFeedbackMsg({ type: 'error', text: err?.message || 'Failed to generate Purchase Order' });
    },
  });

  const handleCreatePo = (e: React.FormEvent) => {
    e.preventDefault();
    if (!reqIdInput || !supplierIdInput) return;
    createMutation.mutate({
      requisitionId: Number(reqIdInput),
      supplierId: Number(supplierIdInput),
      shipToWarehouseId: Number(warehouseIdInput) || 1,
    });
  };

  const getStatusBadge = (status: PurchaseOrderStatus) => {
    switch (status) {
      case 'DRAFT':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-slate-100 text-slate-700 border border-slate-300">DRAFT</span>;
      case 'CONFIRMED':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-blue-100 text-blue-800 border border-blue-200">CONFIRMED (COMMITTED)</span>;
      case 'PARTIALLY_RECEIVED':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-amber-100 text-amber-800 border border-amber-200">PARTIALLY RECEIVED</span>;
      case 'FULLY_RECEIVED':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-emerald-100 text-emerald-800 border border-emerald-200">FULLY RECEIVED</span>;
      case 'CLOSED':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-purple-100 text-purple-800 border border-purple-200">CLOSED</span>;
      case 'CANCELLED':
        return <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-rose-100 text-rose-800 border border-rose-200">CANCELLED</span>;
    }
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-xl font-bold text-slate-800">Purchase Orders</h2>
          <p className="text-sm text-slate-500">Manage PO lifecycles, budget commitment triggers, and delivery milestones</p>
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
            <span>Generate PO</span>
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

      {/* Filter Tabs */}
      <div className="flex border-b border-slate-200 space-x-4 text-sm font-medium text-slate-600">
        {['ALL', 'DRAFT', 'CONFIRMED', 'PARTIALLY_RECEIVED', 'FULLY_RECEIVED', 'CANCELLED'].map((st) => (
          <button
            key={st}
            onClick={() => setStatusFilter(st)}
            className={`pb-3 transition-colors ${
              statusFilter === st
                ? 'border-b-2 border-blue-600 text-blue-600 font-semibold'
                : 'hover:text-slate-900'
            }`}
          >
            {st}
          </button>
        ))}
      </div>

      {/* PO List Table */}
      <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
        {isLoading ? (
          <div className="p-8 text-center text-slate-500 text-sm">Loading purchase orders...</div>
        ) : orders.length === 0 ? (
          <div className="p-12 text-center space-y-3">
            <Package className="w-12 h-12 text-slate-300 mx-auto" />
            <h3 className="text-base font-semibold text-slate-700">No Purchase Orders Found</h3>
            <p className="text-sm text-slate-500">Generate a PO from an approved requisition or winning RFQ award.</p>
          </div>
        ) : (
          <table className="w-full text-left text-sm text-slate-700">
            <thead className="bg-slate-50 border-b border-slate-200 text-xs uppercase text-slate-500 font-semibold">
              <tr>
                <th className="px-6 py-3.5">PO Number</th>
                <th className="px-6 py-3.5">Supplier</th>
                <th className="px-6 py-3.5">Requisition</th>
                <th className="px-6 py-3.5">Ship To</th>
                <th className="px-6 py-3.5">Grand Total</th>
                <th className="px-6 py-3.5">Status</th>
                <th className="px-6 py-3.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {orders.map((po) => (
                <tr key={po.id} className="hover:bg-slate-50/70 transition">
                  <td className="px-6 py-4 font-mono font-semibold text-blue-600">{po.poNumber}</td>
                  <td className="px-6 py-4">
                    <div className="font-medium text-slate-900">{po.supplierCompanyName}</div>
                    <div className="text-xs text-slate-400">ID #{po.supplierId}</div>
                  </td>
                  <td className="px-6 py-4">
                    <span className="font-mono text-xs font-medium text-slate-600">{po.requisitionNumber}</span>
                  </td>
                  <td className="px-6 py-4 text-slate-600">{po.shipToWarehouseName}</td>
                  <td className="px-6 py-4 font-semibold text-slate-900">
                    {po.currency} {po.grandTotal?.toLocaleString()}
                  </td>
                  <td className="px-6 py-4">{getStatusBadge(po.status)}</td>
                  <td className="px-6 py-4 text-right">
                    <button
                      onClick={() => setSelectedPo(po)}
                      className="px-3 py-1.5 text-xs font-semibold text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-md transition"
                    >
                      View Details
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {/* PO Detail & Confirmation Modal */}
      {selectedPo && (
        <div className="fixed inset-0 bg-slate-900/40 backdrop-blur-sm flex items-center justify-center p-4 z-50">
          <div className="bg-white rounded-xl shadow-xl max-w-2xl w-full border border-slate-200 overflow-hidden">
            <div className="p-6 border-b border-slate-200 flex items-center justify-between">
              <div>
                <h3 className="text-lg font-bold text-slate-900">{selectedPo.poNumber}</h3>
                <p className="text-xs text-slate-500">Linked to Requisition: {selectedPo.requisitionNumber}</p>
              </div>
              <div>{getStatusBadge(selectedPo.status)}</div>
            </div>

            <div className="p-6 space-y-4 max-h-[60vh] overflow-y-auto">
              <div className="grid grid-cols-2 gap-4 text-sm bg-slate-50 p-4 rounded-lg">
                <div>
                  <span className="text-xs text-slate-400 block">Supplier</span>
                  <span className="font-semibold text-slate-800">{selectedPo.supplierCompanyName}</span>
                </div>
                <div>
                  <span className="text-xs text-slate-400 block">Destination Warehouse</span>
                  <span className="font-semibold text-slate-800">{selectedPo.shipToWarehouseName}</span>
                </div>
                <div>
                  <span className="text-xs text-slate-400 block">Grand Total</span>
                  <span className="font-bold text-emerald-600 text-base">
                    {selectedPo.currency} {selectedPo.grandTotal?.toLocaleString()}
                  </span>
                </div>
                <div>
                  <span className="text-xs text-slate-400 block">Tax Amount</span>
                  <span className="font-medium text-slate-700">
                    {selectedPo.currency} {selectedPo.taxTotal?.toLocaleString()}
                  </span>
                </div>
              </div>

              {/* Line Items */}
              <div>
                <h4 className="text-xs font-bold uppercase text-slate-500 mb-2">Order Line Items</h4>
                <div className="border border-slate-200 rounded-lg overflow-hidden">
                  <table className="w-full text-left text-xs text-slate-700">
                    <thead className="bg-slate-50 border-b border-slate-200 font-semibold">
                      <tr>
                        <th className="px-3 py-2">Item</th>
                        <th className="px-3 py-2 text-right">Qty</th>
                        <th className="px-3 py-2 text-right">Unit Price</th>
                        <th className="px-3 py-2 text-right">Tax</th>
                        <th className="px-3 py-2 text-right">Total</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {selectedPo.items.map((item) => (
                        <tr key={item.id}>
                          <td className="px-3 py-2 font-medium">{item.name}</td>
                          <td className="px-3 py-2 text-right">{item.quantity}</td>
                          <td className="px-3 py-2 text-right">₹{item.unitPrice?.toLocaleString()}</td>
                          <td className="px-3 py-2 text-right">{item.taxRate}%</td>
                          <td className="px-3 py-2 text-right font-semibold">₹{item.lineTotal?.toLocaleString()}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>

              {/* Financial commitment note */}
              {selectedPo.status === 'DRAFT' && (
                <div className="p-3 bg-amber-50 border border-amber-200 rounded-lg flex items-start space-x-2 text-xs text-amber-800">
                  <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>
                    <strong>BR-22:</strong> Confirming this PO will transition reserved budget of{' '}
                    <strong>{selectedPo.currency} {selectedPo.grandTotal?.toLocaleString()}</strong> into an active{' '}
                    <strong>COMMITMENT</strong> in the department ledger.
                  </span>
                </div>
              )}
            </div>

            <div className="p-4 bg-slate-50 border-t border-slate-200 flex items-center justify-between">
              <button
                onClick={() => setSelectedPo(null)}
                className="px-4 py-2 text-sm text-slate-600 hover:text-slate-800 font-semibold transition"
              >
                Close
              </button>

              <div className="flex space-x-3">
                {selectedPo.status === 'DRAFT' && (
                  <>
                    <button
                      onClick={() => cancelMutation.mutate(selectedPo.id)}
                      disabled={cancelMutation.isPending}
                      className="px-4 py-2 bg-rose-50 hover:bg-rose-100 text-rose-700 text-sm font-semibold rounded-lg border border-rose-200 transition"
                    >
                      Cancel PO
                    </button>
                    <button
                      onClick={() => confirmMutation.mutate(selectedPo.id)}
                      disabled={confirmMutation.isPending}
                      className="px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white text-sm font-semibold rounded-lg shadow-sm transition"
                    >
                      {confirmMutation.isPending ? 'Confirming...' : 'Confirm PO (Commit Budget)'}
                    </button>
                  </>
                )}
                {selectedPo.status === 'CONFIRMED' && (
                  <button
                    onClick={() => cancelMutation.mutate(selectedPo.id)}
                    disabled={cancelMutation.isPending}
                    className="px-4 py-2 bg-rose-600 hover:bg-rose-700 text-white text-sm font-semibold rounded-lg transition"
                  >
                    Cancel Order (Uncommit Budget)
                  </button>
                )}
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Generate PO Modal */}
      {showCreateModal && (
        <div className="fixed inset-0 bg-slate-900/40 backdrop-blur-sm flex items-center justify-center p-4 z-50">
          <div className="bg-white rounded-xl shadow-xl max-w-md w-full border border-slate-200 overflow-hidden">
            <div className="p-5 border-b border-slate-200">
              <h3 className="text-base font-bold text-slate-900">Generate Purchase Order</h3>
              <p className="text-xs text-slate-500">Requires an approved requisition & verified supplier (BR-03, BR-09)</p>
            </div>
            <form onSubmit={handleCreatePo} className="p-5 space-y-4">
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">Approved Requisition ID</label>
                <input
                  type="number"
                  required
                  value={reqIdInput}
                  onChange={(e) => setReqIdInput(e.target.value)}
                  placeholder="e.g. 1"
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">Supplier ID</label>
                <input
                  type="number"
                  required
                  value={supplierIdInput}
                  onChange={(e) => setSupplierIdInput(e.target.value)}
                  placeholder="e.g. 1 (Dell) or 2 (Lenovo)"
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">Destination Warehouse ID</label>
                <input
                  type="number"
                  required
                  value={warehouseIdInput}
                  onChange={(e) => setWarehouseIdInput(e.target.value)}
                  placeholder="1"
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500"
                />
              </div>

              <div className="pt-2 flex items-center justify-end space-x-3">
                <button
                  type="button"
                  onClick={() => setShowCreateModal(false)}
                  className="px-4 py-2 text-sm text-slate-600 hover:text-slate-800 font-semibold transition"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={createMutation.isPending}
                  className="px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white text-sm font-semibold rounded-lg shadow-sm transition"
                >
                  {createMutation.isPending ? 'Generating...' : 'Generate PO'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
