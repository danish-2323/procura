import React, { useState, useEffect } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { useAuth } from '@/features/auth/AuthContext';
import { Category, BudgetSummary } from '@/types';
import { Plus, Trash2, X, AlertCircle } from 'lucide-react';

interface Props {
  isOpen: boolean;
  onClose: () => void;
  onSuccess: () => void;
}

interface ItemRow {
  categoryId: number;
  name: string;
  quantity: number;
  estimatedPrice: number;
}

export const RequisitionFormModal: React.FC<Props> = ({ isOpen, onClose, onSuccess }) => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const [justification, setJustification] = useState('');
  const [neededBy, setNeededBy] = useState(() => {
    const d = new Date();
    d.setDate(d.getDate() + 14);
    return d.toISOString().split('T')[0];
  });
  const [items, setItems] = useState<ItemRow[]>([
    { categoryId: 1, name: '', quantity: 1, estimatedPrice: 0 }
  ]);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  // Fetch categories
  const { data: categoriesData } = useQuery({
    queryKey: ['categories'],
    queryFn: () => apiClient<{ data: Category[] }>('/catalog/categories'),
  });
  const categories = categoriesData?.data || [];

  // Fetch department budget summary
  const deptId = user?.departmentId || 1;
  const { data: budgetData } = useQuery({
    queryKey: ['budget', deptId],
    queryFn: () => apiClient<{ data: BudgetSummary }>(`/departments/${deptId}/budget/summary`),
    enabled: !!deptId,
  });
  const budget = budgetData?.data;

  // Initialize first item's categoryId when categories load
  useEffect(() => {
    if (categories.length > 0 && items[0].categoryId === 1) {
      setItems([{ ...items[0], categoryId: categories[0].id }]);
    }
  }, [categories]);

  const totalAmount = items.reduce(
    (sum, item) => sum + (Number(item.quantity) || 0) * (Number(item.estimatedPrice) || 0),
    0
  );

  const addItemRow = () => {
    setItems([
      ...items,
      { categoryId: categories[0]?.id || 1, name: '', quantity: 1, estimatedPrice: 0 }
    ]);
  };

  const removeItemRow = (index: number) => {
    if (items.length <= 1) return;
    setItems(items.filter((_, i) => i !== index));
  };

  const updateItemRow = (index: number, field: keyof ItemRow, value: any) => {
    const updated = [...items];
    updated[index] = { ...updated[index], [field]: value };
    setItems(updated);
  };

  const createMutation = useMutation({
    mutationFn: async (submitForApproval: boolean) => {
      setErrorMsg(null);
      // Validate
      if (!justification.trim()) throw new Error('Justification is required');
      if (items.some(i => !i.name.trim())) throw new Error('All items must have a name/description');
      if (items.some(i => i.quantity <= 0)) throw new Error('All quantities must be at least 1');
      if (items.some(i => i.estimatedPrice < 0)) throw new Error('Estimated price cannot be negative');

      const payload = {
        departmentId: deptId,
        justification: justification.trim(),
        neededBy,
        items: items.map(i => ({
          categoryId: Number(i.categoryId),
          name: i.name.trim(),
          quantity: Number(i.quantity),
          estimatedPrice: Number(i.estimatedPrice)
        }))
      };

      const res = await apiClient<{ data: { id: number } }>('/requisitions', {
        method: 'POST',
        body: JSON.stringify(payload)
      });

      if (submitForApproval && res?.data?.id) {
        await apiClient(`/requisitions/${res.data.id}/submit`, { method: 'POST' });
      }

      return res.data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['requisitions'] });
      queryClient.invalidateQueries({ queryKey: ['budget', deptId] });
      onSuccess();
      onClose();
    },
    onError: (err: any) => {
      setErrorMsg(err.message || 'Failed to create requisition');
    }
  });

  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
      <div className="w-full max-w-3xl rounded-xl bg-white shadow-2xl max-h-[90vh] flex flex-col">
        {/* Header */}
        <div className="flex items-center justify-between border-b px-6 py-4">
          <div>
            <h2 className="text-xl font-bold text-slate-900">Create Purchase Requisition</h2>
            <p className="text-sm text-slate-500">
              Department: {budget?.departmentName || 'Engineering'}
            </p>
          </div>
          <button onClick={onClose} className="rounded-lg p-2 text-slate-400 hover:bg-slate-100">
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Content */}
        <div className="overflow-y-auto p-6 space-y-6 flex-1">
          {errorMsg && (
            <div className="flex items-center gap-2 rounded-lg bg-red-50 p-3 text-sm text-red-700">
              <AlertCircle className="h-4 w-4 shrink-0" />
              <span>{errorMsg}</span>
            </div>
          )}

          {/* Budget Impact Card */}
          {budget && (
            <div className="rounded-lg border border-slate-200 bg-slate-50 p-4 grid grid-cols-3 gap-4 text-center">
              <div>
                <p className="text-xs font-medium text-slate-500">Total Budget</p>
                <p className="text-base font-semibold text-slate-900">
                  ₹{Number(budget.allocated).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
                </p>
              </div>
              <div>
                <p className="text-xs font-medium text-slate-500">Available Budget</p>
                <p className={`text-base font-semibold ${budget.available < totalAmount ? 'text-red-600' : 'text-emerald-600'}`}>
                  ₹{Number(budget.available).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
                </p>
              </div>
              <div>
                <p className="text-xs font-medium text-slate-500">Requisition Impact</p>
                <p className="text-base font-semibold text-blue-600">
                  ₹{totalAmount.toLocaleString('en-IN', { minimumFractionDigits: 2 })}
                </p>
              </div>
            </div>
          )}

          {/* Justification & Needed By */}
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">
                Business Justification *
              </label>
              <textarea
                value={justification}
                onChange={e => setJustification(e.target.value)}
                placeholder="Reason for purchase (e.g. Q3 engineering team laptop upgrades)"
                rows={2}
                className="w-full rounded-lg border border-slate-300 p-2.5 text-sm focus:border-blue-500 focus:outline-none"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">
                Required By Date *
              </label>
              <input
                type="date"
                value={neededBy}
                onChange={e => setNeededBy(e.target.value)}
                className="w-full rounded-lg border border-slate-300 p-2.5 text-sm focus:border-blue-500 focus:outline-none"
              />
            </div>
          </div>

          {/* Line items table */}
          <div>
            <div className="flex items-center justify-between mb-2">
              <h3 className="text-sm font-semibold text-slate-900">Line Items</h3>
              <button
                type="button"
                onClick={addItemRow}
                className="inline-flex items-center gap-1 text-xs font-medium text-blue-600 hover:text-blue-800"
              >
                <Plus className="h-3.5 w-3.5" /> Add Item
              </button>
            </div>

            <div className="space-y-3">
              {items.map((item, idx) => (
                <div key={idx} className="flex items-center gap-2 rounded-lg border border-slate-200 p-3 bg-white">
                  <div className="w-1/4">
                    <label className="block text-[11px] font-medium text-slate-400 mb-0.5">Category</label>
                    <select
                      value={item.categoryId}
                      onChange={e => updateItemRow(idx, 'categoryId', Number(e.target.value))}
                      className="w-full rounded-md border border-slate-300 p-1.5 text-xs focus:border-blue-500 focus:outline-none"
                    >
                      {categories.map(c => (
                        <option key={c.id} value={c.id}>{c.name}</option>
                      ))}
                    </select>
                  </div>
                  <div className="flex-1">
                    <label className="block text-[11px] font-medium text-slate-400 mb-0.5">Item Name / Model</label>
                    <input
                      type="text"
                      placeholder="e.g. MacBook Pro M3 16GB"
                      value={item.name}
                      onChange={e => updateItemRow(idx, 'name', e.target.value)}
                      className="w-full rounded-md border border-slate-300 p-1.5 text-xs focus:border-blue-500 focus:outline-none"
                    />
                  </div>
                  <div className="w-20">
                    <label className="block text-[11px] font-medium text-slate-400 mb-0.5">Qty</label>
                    <input
                      type="number"
                      min="1"
                      value={item.quantity}
                      onChange={e => updateItemRow(idx, 'quantity', Math.max(1, parseInt(e.target.value) || 1))}
                      className="w-full rounded-md border border-slate-300 p-1.5 text-xs focus:border-blue-500 focus:outline-none"
                    />
                  </div>
                  <div className="w-28">
                    <label className="block text-[11px] font-medium text-slate-400 mb-0.5">Unit Price (₹)</label>
                    <input
                      type="number"
                      min="0"
                      step="100"
                      value={item.estimatedPrice}
                      onChange={e => updateItemRow(idx, 'estimatedPrice', Math.max(0, parseFloat(e.target.value) || 0))}
                      className="w-full rounded-md border border-slate-300 p-1.5 text-xs focus:border-blue-500 focus:outline-none"
                    />
                  </div>
                  <div className="w-28 text-right">
                    <label className="block text-[11px] font-medium text-slate-400 mb-0.5">Line Total</label>
                    <span className="text-xs font-semibold text-slate-800">
                      ₹{((item.quantity || 0) * (item.estimatedPrice || 0)).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
                    </span>
                  </div>
                  <div className="pt-3">
                    <button
                      type="button"
                      disabled={items.length <= 1}
                      onClick={() => removeItemRow(idx)}
                      className="text-slate-400 hover:text-red-500 disabled:opacity-30"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>

        {/* Footer */}
        <div className="flex items-center justify-between border-t px-6 py-4 bg-slate-50 rounded-b-xl">
          <div className="text-left">
            <span className="text-xs text-slate-500">Estimated Requisition Total:</span>
            <p className="text-lg font-bold text-slate-900">
              ₹{totalAmount.toLocaleString('en-IN', { minimumFractionDigits: 2 })} <span className="text-xs font-normal text-slate-500">INR</span>
            </p>
          </div>
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-100"
            >
              Cancel
            </button>
            <button
              type="button"
              disabled={createMutation.isPending}
              onClick={() => createMutation.mutate(false)}
              className="rounded-lg border border-blue-600 px-4 py-2 text-sm font-medium text-blue-600 hover:bg-blue-50 disabled:opacity-50"
            >
              Save as Draft
            </button>
            <button
              type="button"
              disabled={createMutation.isPending}
              onClick={() => createMutation.mutate(true)}
              className="rounded-lg bg-blue-600 px-5 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50"
            >
              {createMutation.isPending ? 'Submitting...' : 'Submit for Approval'}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
