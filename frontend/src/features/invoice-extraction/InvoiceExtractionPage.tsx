import React, { useState, useEffect } from 'react';
import {
  Upload, FileText, CheckCircle, AlertTriangle, Clock, RefreshCw,
  Eye, FileCheck
} from 'lucide-react';
import { apiClient } from '@/lib/api';

interface InvoiceDocumentDto {
  id: number;
  documentUuid: string;
  originalFilename: string;
  contentType: string;
  fileSizeBytes: number;
  status: string;
  supplierName?: string;
  poNumber?: string;
  invoiceId?: number;
  createdAt: string;
}

interface ExtractedField<T> {
  value: T;
  confidence: number;
  page: number;
  sourceText?: string;
  status: string;
}

interface ExtractedLineItem {
  description: ExtractedField<string>;
  itemCode: ExtractedField<string>;
  quantity: ExtractedField<number>;
  unitPrice: ExtractedField<number>;
  taxRate: ExtractedField<number>;
  lineTotal: ExtractedField<number>;
}

interface StructuredInvoiceData {
  supplierName: ExtractedField<string>;
  supplierGstin: ExtractedField<string>;
  invoiceNumber: ExtractedField<string>;
  invoiceDate: ExtractedField<string>;
  dueDate: ExtractedField<string>;
  poReference: ExtractedField<string>;
  currency: ExtractedField<string>;
  lineItems: ExtractedLineItem[];
  subtotal: ExtractedField<number>;
  totalTax: ExtractedField<number>;
  grandTotal: ExtractedField<number>;
}

interface DocumentExtractionResultDto {
  id: number;
  documentId: number;
  rawOcrText: string;
  structuredData?: StructuredInvoiceData;
  overallConfidence: number;
  validationStatus: string;
  validationNotes?: string;
}

export const InvoiceExtractionPage: React.FC = () => {
  const [documents, setDocuments] = useState<InvoiceDocumentDto[]>([]);
  const [selectedDoc, setSelectedDoc] = useState<InvoiceDocumentDto | null>(null);
  const [extractionResult, setExtractionResult] = useState<DocumentExtractionResultDto | null>(null);
  const [uploading, setUploading] = useState(false);
  const [reviewNotes, setReviewNotes] = useState('');

  const fetchDocuments = async () => {
    try {
      const res = await apiClient<{ content: InvoiceDocumentDto[] }>('/invoice-documents');
      if (res?.content) {
        setDocuments(res.content);
      }
    } catch (e) {
      console.error('Failed to load documents', e);
    }
  };

  useEffect(() => {
    fetchDocuments();
  }, []);

  const handleFileUpload = async (event: React.ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    if (!file) return;

    const formData = new FormData();
    formData.append('file', file);

    setUploading(true);
    try {
      const token = localStorage.getItem('token');
      const response = await fetch('/api/v1/invoice-documents', {
        method: 'POST',
        headers: token ? { Authorization: `Bearer ${token}` } : {},
        body: formData,
      });
      if (!response.ok) {
        const errJson = await response.json().catch(() => ({}));
        throw new Error(errJson.message || 'Upload failed');
      }
      fetchDocuments();
    } catch (err: any) {
      alert(err.message || 'Failed to upload document');
    } finally {
      setUploading(false);
    }
  };

  const selectDocument = async (doc: InvoiceDocumentDto) => {
    setSelectedDoc(doc);
    try {
      const res = await apiClient<DocumentExtractionResultDto>(`/invoice-documents/${doc.id}/extraction`);
      setExtractionResult(res);
    } catch {
      setExtractionResult(null);
    }
  };

  const confirmExtraction = async () => {
    if (!selectedDoc || !extractionResult) return;
    try {
      await apiClient(`/invoice-documents/${selectedDoc.id}/review`, {
        method: 'PUT',
        body: JSON.stringify({
          reviewAction: 'CONFIRMED',
          reviewerNotes: reviewNotes || 'Confirmed by Finance User',
        }),
      });
      alert('Extraction reviewed and confirmed!');
      selectDocument(selectedDoc);
      fetchDocuments();
    } catch (err: any) {
      alert(err.message || 'Review failed');
    }
  };

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <div className="flex justify-between items-center bg-white p-6 rounded-xl border border-slate-200 shadow-sm">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 flex items-center gap-2">
            <FileText className="w-7 h-7 text-indigo-600" />
            AI Document Intelligence & Invoice OCR
          </h1>
          <p className="text-sm text-slate-500 mt-1">
            Automated PDF/Image OCR, AI field extraction, confidence validation, and human verification before 3-way matching.
          </p>
        </div>

        <div>
          <label className="cursor-pointer bg-indigo-600 hover:bg-indigo-700 text-white font-medium py-2.5 px-4 rounded-lg flex items-center gap-2 shadow-sm transition">
            <Upload className="w-4 h-4" />
            <span>{uploading ? 'Uploading...' : 'Upload Invoice File'}</span>
            <input
              type="file"
              className="hidden"
              accept=".pdf,.png,.jpg,.jpeg"
              onChange={handleFileUpload}
              disabled={uploading}
            />
          </label>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        {/* Document Queue (Left 4 cols) */}
        <div className="lg:col-span-4 bg-white p-5 rounded-xl border border-slate-200 shadow-sm flex flex-col h-[750px]">
          <div className="flex justify-between items-center mb-4">
            <h2 className="font-semibold text-slate-800">Processing Documents</h2>
            <button
              onClick={fetchDocuments}
              className="text-xs text-indigo-600 hover:text-indigo-800 flex items-center gap-1"
            >
              <RefreshCw className="w-3.5 h-3.5" /> Refresh
            </button>
          </div>

          <div className="flex-1 overflow-y-auto space-y-2 pr-1">
            {documents.length === 0 ? (
              <div className="text-center py-12 text-slate-400 text-sm">
                No invoice documents uploaded yet.
              </div>
            ) : (
              documents.map((doc) => (
                <div
                  key={doc.id}
                  onClick={() => selectDocument(doc)}
                  className={`p-3.5 rounded-lg border cursor-pointer transition flex items-center justify-between ${
                    selectedDoc?.id === doc.id
                      ? 'border-indigo-600 bg-indigo-50/50'
                      : 'border-slate-200 hover:border-slate-300'
                  }`}
                >
                  <div className="flex items-center gap-3">
                    <div className="p-2 bg-slate-100 rounded text-slate-600">
                      <FileText className="w-4 h-4" />
                    </div>
                    <div>
                      <div className="text-sm font-medium text-slate-900 truncate max-w-[160px]">
                        {doc.originalFilename}
                      </div>
                      <div className="text-xs text-slate-400">
                        {new Date(doc.createdAt).toLocaleDateString()}
                      </div>
                    </div>
                  </div>

                  <div>
                    <span className={`text-[11px] px-2 py-0.5 rounded-full font-medium ${
                      doc.status === 'SUBMITTED' ? 'bg-emerald-100 text-emerald-800' :
                      doc.status === 'REVIEW_REQUIRED' ? 'bg-amber-100 text-amber-800' :
                      doc.status === 'FAILED' ? 'bg-rose-100 text-rose-800' :
                      'bg-slate-100 text-slate-800'
                    }`}>
                      {doc.status}
                    </span>
                  </div>
                </div>
              ))
            )}
          </div>
        </div>

        {/* Extraction Review Workspace (Right 8 cols) */}
        <div className="lg:col-span-8 bg-white p-6 rounded-xl border border-slate-200 shadow-sm h-[750px] overflow-y-auto">
          {!selectedDoc ? (
            <div className="h-full flex flex-col items-center justify-center text-slate-400">
              <Eye className="w-12 h-12 stroke-[1.5] mb-2 text-slate-300" />
              <p className="text-base font-medium text-slate-600">Select an uploaded document</p>
              <p className="text-xs mt-1">Review OCR output, inspect confidence metrics, and confirm before Phase 5 matching</p>
            </div>
          ) : (
            <div className="space-y-6">
              {/* Document Overview Header */}
              <div className="flex justify-between items-center pb-4 border-b border-slate-100">
                <div>
                  <h3 className="text-lg font-bold text-slate-900">{selectedDoc.originalFilename}</h3>
                  <p className="text-xs text-slate-400">UUID: {selectedDoc.documentUuid}</p>
                </div>
                <div className="flex items-center gap-2">
                  <span className="text-xs px-2.5 py-1 bg-slate-100 text-slate-700 rounded-md font-mono">
                    Status: {selectedDoc.status}
                  </span>
                </div>
              </div>

              {extractionResult ? (
                <>
                  {/* Confidence & Validation Banner */}
                  <div className={`p-4 rounded-xl border flex items-center justify-between ${
                    extractionResult.validationStatus === 'VALID'
                      ? 'bg-emerald-50 border-emerald-200 text-emerald-900'
                      : 'bg-amber-50 border-amber-200 text-amber-900'
                  }`}>
                    <div className="flex items-center gap-3">
                      {extractionResult.validationStatus === 'VALID' ? (
                        <CheckCircle className="w-5 h-5 text-emerald-600" />
                      ) : (
                        <AlertTriangle className="w-5 h-5 text-amber-600" />
                      )}
                      <div>
                        <div className="text-sm font-semibold">
                          Validation Status: {extractionResult.validationStatus}
                        </div>
                        <div className="text-xs opacity-80">
                          {extractionResult.validationNotes || 'All mandatory fields reconciled deterministically'}
                        </div>
                      </div>
                    </div>

                    <div className="text-right">
                      <div className="text-xs uppercase tracking-wider font-semibold opacity-75">Confidence</div>
                      <div className="text-lg font-bold">
                        {(Number(extractionResult.overallConfidence) * 100).toFixed(1)}%
                      </div>
                    </div>
                  </div>

                  {/* Extracted Fields */}
                  {extractionResult.structuredData && (
                    <div className="space-y-4">
                      <h4 className="text-sm font-bold text-slate-900 uppercase tracking-wider">
                        Extracted Invoice Header
                      </h4>

                      <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
                        <div className="p-3 bg-slate-50 rounded-lg border border-slate-100">
                          <span className="text-xs text-slate-500">Invoice Number</span>
                          <div className="text-sm font-bold text-slate-800">
                            {extractionResult.structuredData.invoiceNumber?.value || 'N/A'}
                          </div>
                        </div>

                        <div className="p-3 bg-slate-50 rounded-lg border border-slate-100">
                          <span className="text-xs text-slate-500">Invoice Date</span>
                          <div className="text-sm font-bold text-slate-800">
                            {extractionResult.structuredData.invoiceDate?.value || 'N/A'}
                          </div>
                        </div>

                        <div className="p-3 bg-slate-50 rounded-lg border border-slate-100">
                          <span className="text-xs text-slate-500">PO Reference</span>
                          <div className="text-sm font-bold text-slate-800">
                            {extractionResult.structuredData.poReference?.value || 'N/A'}
                          </div>
                        </div>

                        <div className="p-3 bg-slate-50 rounded-lg border border-slate-100">
                          <span className="text-xs text-slate-500">Grand Total</span>
                          <div className="text-sm font-bold text-indigo-700">
                            ₹{Number(extractionResult.structuredData.grandTotal?.value || 0).toLocaleString()}
                          </div>
                        </div>
                      </div>

                      {/* Line Items */}
                      <h4 className="text-sm font-bold text-slate-900 uppercase tracking-wider pt-2">
                        Line Items ({extractionResult.structuredData.lineItems?.length || 0})
                      </h4>

                      <div className="border border-slate-200 rounded-lg overflow-hidden">
                        <table className="w-full text-left text-xs">
                          <thead className="bg-slate-50 border-b border-slate-200 text-slate-600 font-medium">
                            <tr>
                              <th className="p-2.5">Description</th>
                              <th className="p-2.5">Qty</th>
                              <th className="p-2.5">Rate</th>
                              <th className="p-2.5">Tax</th>
                              <th className="p-2.5 text-right">Line Total</th>
                            </tr>
                          </thead>
                          <tbody className="divide-y divide-slate-100">
                            {extractionResult.structuredData.lineItems?.map((item, idx) => (
                              <tr key={idx} className="hover:bg-slate-50/50">
                                <td className="p-2.5 font-medium text-slate-800">{item.description?.value}</td>
                                <td className="p-2.5">{item.quantity?.value}</td>
                                <td className="p-2.5">₹{item.unitPrice?.value}</td>
                                <td className="p-2.5">{item.taxRate?.value}%</td>
                                <td className="p-2.5 text-right font-bold text-slate-900">₹{item.lineTotal?.value}</td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    </div>
                  )}

                  {/* Human-in-the-Loop Actions */}
                  <div className="pt-4 border-t border-slate-100 space-y-3">
                    <input
                      type="text"
                      placeholder="Add audit/review comments..."
                      value={reviewNotes}
                      onChange={(e) => setReviewNotes(e.target.value)}
                      className="w-full text-xs p-2.5 border border-slate-300 rounded-lg"
                    />

                    <div className="flex justify-end gap-3">
                      <button
                        onClick={confirmExtraction}
                        className="px-4 py-2 bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-lg flex items-center gap-1.5 shadow-sm transition"
                      >
                        <FileCheck className="w-4 h-4" /> Confirm Data & Ready For Matching
                      </button>
                    </div>
                  </div>
                </>
              ) : (
                <div className="py-12 text-center text-slate-400">
                  <Clock className="w-8 h-8 mx-auto mb-2 animate-spin text-slate-300" />
                  <p className="text-sm">OCR and AI extraction in progress...</p>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
export default InvoiceExtractionPage;
