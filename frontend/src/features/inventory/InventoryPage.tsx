import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { InventoryItem, InventoryMovement } from '@/types';
import {
  Boxes,
  ShieldAlert,
  RefreshCw,
  Search,
  CheckCircle2,
} from 'lucide-react';

export const InventoryPage: React.FC = () => {
  const [searchTerm, setSearchTerm] = useState('');
  const [activeTab, setActiveTab] = useState<'STOCK' | 'MOVEMENTS'>('STOCK');

  // Fetch Inventory items
  const { data: stockData, isLoading: stockLoading, refetch: refetchStock } = useQuery<{ success: boolean; data: InventoryItem[] }>({
    queryKey: ['inventory'],
    queryFn: () => apiClient('/inventory'),
  });

  // Fetch Inventory movements
  const { data: movementsData, isLoading: movLoading, refetch: refetchMovements } = useQuery<{ success: boolean; data: InventoryMovement[] }>({
    queryKey: ['inventory-movements'],
    queryFn: () => apiClient('/inventory/movements'),
  });

  const stockList = stockData?.data || [];
  const movementsList = movementsData?.data || [];

  const filteredStock = stockList.filter(
    (item) =>
      item.itemName.toLowerCase().includes(searchTerm.toLowerCase()) ||
      (item.warehouseName && item.warehouseName.toLowerCase().includes(searchTerm.toLowerCase()))
  );

  const totalAvailable = stockList.reduce((acc, i) => acc + (i.availableQty || 0), 0);
  const totalQuarantine = stockList.reduce((acc, i) => acc + (i.quarantineQty || 0), 0);

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-xl font-bold text-slate-800">Inventory & Quarantine Holds</h2>
          <p className="text-sm text-slate-500">Track available warehouse inventory and quality quarantine holds (BR-29)</p>
        </div>
        <div className="flex items-center space-x-3">
          <button
            onClick={() => {
              refetchStock();
              refetchMovements();
            }}
            className="p-2 text-slate-600 hover:text-slate-900 border border-slate-300 rounded-lg hover:bg-slate-50 transition"
            title="Refresh"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* KPI Cards */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
        <div className="bg-white p-5 rounded-xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 bg-blue-50 text-blue-600 rounded-xl">
            <Boxes className="w-6 h-6" />
          </div>
          <div>
            <span className="text-xs uppercase font-bold text-slate-400">Total Catalog SKUs</span>
            <div className="text-2xl font-bold text-slate-800">{stockList.length}</div>
          </div>
        </div>

        <div className="bg-white p-5 rounded-xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 bg-emerald-50 text-emerald-600 rounded-xl">
            <CheckCircle2 className="w-6 h-6" />
          </div>
          <div>
            <span className="text-xs uppercase font-bold text-emerald-600">Available Stock</span>
            <div className="text-2xl font-bold text-slate-800">{totalAvailable} units</div>
          </div>
        </div>

        <div className="bg-white p-5 rounded-xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 bg-amber-50 text-amber-600 rounded-xl">
            <ShieldAlert className="w-6 h-6" />
          </div>
          <div>
            <span className="text-xs uppercase font-bold text-amber-600">Quarantine Holds (BR-29)</span>
            <div className="text-2xl font-bold text-slate-800">{totalQuarantine} units</div>
          </div>
        </div>
      </div>

      {/* Tab Controls */}
      <div className="flex items-center justify-between border-b border-slate-200">
        <div className="flex space-x-4 text-sm font-medium">
          <button
            onClick={() => setActiveTab('STOCK')}
            className={`pb-3 transition ${
              activeTab === 'STOCK'
                ? 'border-b-2 border-blue-600 text-blue-600 font-semibold'
                : 'text-slate-500 hover:text-slate-800'
            }`}
          >
            Current Stock Levels
          </button>
          <button
            onClick={() => setActiveTab('MOVEMENTS')}
            className={`pb-3 transition ${
              activeTab === 'MOVEMENTS'
                ? 'border-b-2 border-blue-600 text-blue-600 font-semibold'
                : 'text-slate-500 hover:text-slate-800'
            }`}
          >
            Intake Movement Ledger
          </button>
        </div>

        {activeTab === 'STOCK' && (
          <div className="relative mb-2">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2.5" />
            <input
              type="text"
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
              placeholder="Search items or warehouse..."
              className="pl-9 pr-3 py-1.5 text-xs border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500"
            />
          </div>
        )}
      </div>

      {/* Tab 1: Current Stock */}
      {activeTab === 'STOCK' && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          {stockLoading ? (
            <div className="p-8 text-center text-slate-500 text-sm">Loading stock levels...</div>
          ) : filteredStock.length === 0 ? (
            <div className="p-12 text-center text-slate-500 text-sm">No inventory items matched your criteria.</div>
          ) : (
            <table className="w-full text-left text-sm text-slate-700">
              <thead className="bg-slate-50 border-b border-slate-200 text-xs uppercase text-slate-500 font-semibold">
                <tr>
                  <th className="px-6 py-3.5">Catalog Item</th>
                  <th className="px-6 py-3.5">Warehouse Location</th>
                  <th className="px-6 py-3.5 text-right">Available Stock</th>
                  <th className="px-6 py-3.5 text-right">Quarantine Holds</th>
                  <th className="px-6 py-3.5 text-right">Reorder Level</th>
                  <th className="px-6 py-3.5">Last Updated</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {filteredStock.map((item) => (
                  <tr key={item.id} className="hover:bg-slate-50/70 transition">
                    <td className="px-6 py-4">
                      <div className="font-semibold text-slate-900">{item.itemName}</div>
                      <div className="text-xs text-slate-400">{item.itemDescription || 'SKU Item'}</div>
                    </td>
                    <td className="px-6 py-4">
                      <span className="font-medium text-slate-800">{item.warehouseName || 'Central Hub'}</span>
                      <span className="text-xs text-slate-400 block font-mono">{item.warehouseCode || 'WH-01'}</span>
                    </td>
                    <td className="px-6 py-4 text-right">
                      <span className="font-bold text-emerald-600 text-base">{item.availableQty}</span>
                    </td>
                    <td className="px-6 py-4 text-right">
                      {item.quarantineQty > 0 ? (
                        <span className="px-2.5 py-1 text-xs font-bold rounded-full bg-amber-100 text-amber-800 border border-amber-200">
                          {item.quarantineQty} on hold
                        </span>
                      ) : (
                        <span className="text-xs text-slate-400">0</span>
                      )}
                    </td>
                    <td className="px-6 py-4 text-right text-slate-600">{item.reorderLevel}</td>
                    <td className="px-6 py-4 text-xs text-slate-500">
                      {new Date(item.updatedAt).toLocaleDateString()}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      {/* Tab 2: Movement Ledger */}
      {activeTab === 'MOVEMENTS' && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          {movLoading ? (
            <div className="p-8 text-center text-slate-500 text-sm">Loading movement ledger...</div>
          ) : movementsList.length === 0 ? (
            <div className="p-12 text-center text-slate-500 text-sm">No inventory movements recorded yet.</div>
          ) : (
            <table className="w-full text-left text-sm text-slate-700">
              <thead className="bg-slate-50 border-b border-slate-200 text-xs uppercase text-slate-500 font-semibold">
                <tr>
                  <th className="px-6 py-3.5">Timestamp</th>
                  <th className="px-6 py-3.5">Item</th>
                  <th className="px-6 py-3.5">Movement Type</th>
                  <th className="px-6 py-3.5 text-right">Quantity</th>
                  <th className="px-6 py-3.5">Reference</th>
                  <th className="px-6 py-3.5">Audit Remarks</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {movementsList.map((m) => (
                  <tr key={m.id} className="hover:bg-slate-50/70 transition">
                    <td className="px-6 py-4 text-xs font-mono text-slate-500">
                      {new Date(m.createdAt).toLocaleString()}
                    </td>
                    <td className="px-6 py-4 font-semibold text-slate-900">{m.itemName}</td>
                    <td className="px-6 py-4">
                      {m.movementType === 'RECEIPT_ACCEPTED' ? (
                        <span className="px-2 py-0.5 rounded text-xs font-bold bg-emerald-50 text-emerald-700 border border-emerald-200">
                          RECEIPT ACCEPTED
                        </span>
                      ) : m.movementType === 'RECEIPT_QUARANTINE' ? (
                        <span className="px-2 py-0.5 rounded text-xs font-bold bg-amber-50 text-amber-700 border border-amber-200">
                          RECEIPT QUARANTINE
                        </span>
                      ) : (
                        <span className="px-2 py-0.5 rounded text-xs font-bold bg-slate-100 text-slate-700">
                          {m.movementType}
                        </span>
                      )}
                    </td>
                    <td className="px-6 py-4 text-right font-bold text-slate-800">+{m.quantity}</td>
                    <td className="px-6 py-4 font-mono text-xs text-slate-600">
                      {m.referenceType} #{m.referenceId}
                    </td>
                    <td className="px-6 py-4 text-xs text-slate-500">{m.remarks || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </div>
  );
};
