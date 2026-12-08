import { apiClient } from '../services/apiClient.js';
import {
  formatInr,
  formatQty,
  formatDateTime,
  escapeHtml
} from '../utils/format.js';
import {
  initAppShell,
  showToast,
  openModal,
  closeModal,
  coinBadgeHtml
} from '../utils/ui.js';

let coins = [];
let transactions = [];
let selectedTxType = 'BUY';

async function loadData() {
  const tbody = document.getElementById('txTableBody');
  try {
    const [coinList, txList] = await Promise.all([
      apiClient.getMarketCoins(),
      apiClient.getTransactions({
        coinId: document.getElementById('txCoinFilter')?.value || '',
        txType: document.getElementById('txTypeFilter')?.value || '',
        search: document.getElementById('txSearchInput')?.value || ''
      })
    ]);
    coins = coinList;
    transactions = txList;

    populateCoinSelects();
    renderStats(txList);
    renderTable(txList);
  } catch (err) {
    if (tbody) {
      tbody.innerHTML = `
        <tr>
          <td colspan="9">
            <div class="empty-state">
              <div class="empty-state-title">Unable to load transactions</div>
              <p>${escapeHtml(err.message || 'Please check your connection and retry.')}</p>
              <button class="btn btn-secondary btn-sm" id="retryTxBtn">Retry</button>
            </div>
          </td>
        </tr>
      `;
      document.getElementById('retryTxBtn')?.addEventListener('click', loadData);
    }
    showToast(err.message || 'Failed to load transactions', 'error');
  }
}

function populateCoinSelects() {
  const filterSel = document.getElementById('txCoinFilter');
  const modalSel = document.getElementById('txCoinSelect');

  if (filterSel && filterSel.options.length <= 1) {
    coins.forEach(c => {
      const opt = document.createElement('option');
      opt.value = c.coinId;
      opt.textContent = `${c.name} (${c.symbol})`;
      filterSel.appendChild(opt);
    });
  }

  if (modalSel && modalSel.options.length === 0) {
    coins.forEach(c => {
      const opt = document.createElement('option');
      opt.value = c.coinId;
      opt.textContent = `${c.name} (${c.symbol})`;
      modalSel.appendChild(opt);
    });
  }
}

function renderStats(list) {
  const buys = list.filter(t => t.txType === 'BUY');
  const sells = list.filter(t => t.txType === 'SELL');
  const buyVol = buys.reduce((s, t) => s + Number(t.quantity) * Number(t.pricePerUnitInr), 0);
  const fees = list.reduce((s, t) => s + Number(t.feeInr || 0), 0);

  document.getElementById('txCountKpi').textContent = String(list.length);
  document.getElementById('txSplitKpi').textContent = `${buys.length} Buys • ${sells.length} Sells`;
  document.getElementById('txBuyVolumeKpi').textContent = formatInr(buyVol);
  document.getElementById('txFeesKpi').textContent = formatInr(fees);
}

function renderTable(list) {
  const tbody = document.getElementById('txTableBody');
  if (!list.length) {
    tbody.innerHTML = `
      <tr>
        <td colspan="9">
          <div class="empty-state">
            <div class="empty-state-title">No transactions match your filter</div>
            <p>Log a Buy or Sell transaction to track weighted-average cost basis and P/L.</p>
          </div>
        </td>
      </tr>
    `;
    return;
  }

  tbody.innerHTML = list.map(tx => {
    const isBuy = tx.txType === 'BUY';
    const total = Number(tx.quantity) * Number(tx.pricePerUnitInr);
    return `
      <tr>
        <td class="text-secondary" style="font-size:12px;">${formatDateTime(tx.executedAt)}</td>
        <td>
          <div class="coin-cell">
            ${coinBadgeHtml({ symbol: tx.symbol, color: tx.color })}
            <div>
              <div class="coin-name">${escapeHtml(tx.coinName)}</div>
              <div class="coin-symbol">${escapeHtml(tx.symbol)}</div>
            </div>
          </div>
        </td>
        <td>
          <span class="badge ${isBuy ? 'badge-gain' : 'badge-loss'}">${tx.txType}</span>
        </td>
        <td class="align-right mono">${formatQty(tx.quantity)} ${escapeHtml(tx.symbol)}</td>
        <td class="align-right num">${formatInr(tx.pricePerUnitInr)}</td>
        <td class="align-right num text-secondary">${formatInr(tx.feeInr)}</td>
        <td class="align-right num"><strong>${formatInr(total)}</strong></td>
        <td class="text-secondary" style="max-width:200px;overflow:hidden;text-overflow:ellipsis;">${escapeHtml(tx.notes || '—')}</td>
        <td class="align-right">
          <div style="display:inline-flex;gap:6px;">
            <button class="btn btn-ghost btn-sm" data-edit="${tx.id}">Edit</button>
            <button class="btn btn-danger btn-sm" data-del="${tx.id}">Delete</button>
          </div>
        </td>
      </tr>
    `;
  }).join('');

  tbody.querySelectorAll('button[data-edit]').forEach(btn => {
    btn.addEventListener('click', () => openEditModal(Number(btn.dataset.edit)));
  });

  tbody.querySelectorAll('button[data-del]').forEach(btn => {
    btn.addEventListener('click', () => handleDelete(Number(btn.dataset.del)));
  });
}

function setTxType(type) {
  selectedTxType = type;
  document.querySelectorAll('#txForm [data-txtype]').forEach(b => {
    b.classList.toggle('active', b.dataset.txtype === type);
  });
  updatePreviewTotal();
}

function updatePreviewTotal() {
  const qty = Number(document.getElementById('txQuantity').value || 0);
  const price = Number(document.getElementById('txPrice').value || 0);
  const fee = Number(document.getElementById('txFee').value || 0);
  const gross = qty * price;
  const net = selectedTxType === 'BUY' ? gross + fee : Math.max(0, gross - fee);
  document.getElementById('txPreviewTotal').textContent = formatInr(net);
}

function fillLivePrice(coinId, notifyIfMissing = false) {
  const coin = coins.find(c => c.coinId === coinId);
  if (coin && Number(coin.currentPriceInr) > 0) {
    document.getElementById('txPrice').value = coin.currentPriceInr;
    updatePreviewTotal();
  } else if (notifyIfMissing) {
    showToast('Live INR price unavailable right now; enter price manually.', 'info');
  }
}

function toLocalDateTimeInput(iso) {
  const d = iso ? new Date(iso) : new Date();
  const offset = d.getTimezoneOffset() * 60000;
  return new Date(d.getTime() - offset).toISOString().slice(0, 16);
}

function openCreateModal(defaultCoinId = '') {
  document.getElementById('txModalTitle').textContent = 'Log New Transaction';
  document.getElementById('txEditId').value = '';
  document.getElementById('txFormError').textContent = '';
  setTxType('BUY');

  const coinId = defaultCoinId || coins[0]?.coinId || 'bitcoin';
  document.getElementById('txCoinSelect').value = coinId;
  document.getElementById('txQuantity').value = '';
  fillLivePrice(coinId);
  document.getElementById('txFee').value = '0';
  document.getElementById('txExecutedAt').value = toLocalDateTimeInput();
  document.getElementById('txNotes').value = '';
  updatePreviewTotal();
  openModal('txModal');
}

function openEditModal(id) {
  const tx = transactions.find(t => t.id === id);
  if (!tx) return;
  document.getElementById('txModalTitle').textContent = 'Edit Transaction';
  document.getElementById('txEditId').value = String(tx.id);
  document.getElementById('txFormError').textContent = '';
  setTxType(tx.txType);
  document.getElementById('txCoinSelect').value = tx.coinId;
  document.getElementById('txQuantity').value = tx.quantity;
  document.getElementById('txPrice').value = tx.pricePerUnitInr;
  document.getElementById('txFee').value = tx.feeInr || 0;
  document.getElementById('txExecutedAt').value = toLocalDateTimeInput(tx.executedAt);
  document.getElementById('txNotes').value = tx.notes || '';
  updatePreviewTotal();
  openModal('txModal');
}

async function handleDelete(id) {
  try {
    await apiClient.deleteTransaction(id);
    showToast('Transaction deleted', 'success');
    await loadData();
  } catch (err) {
    showToast(err.message || 'Cannot delete transaction', 'error');
  }
}

function exportCsv() {
  const headers = ['Date', 'Coin', 'Symbol', 'Type', 'Quantity', 'Price_INR', 'Fee_INR', 'Total_INR', 'Notes'];
  const rows = transactions.map(t => [
    t.executedAt,
    t.coinName,
    t.symbol,
    t.txType,
    t.quantity,
    t.pricePerUnitInr,
    t.feeInr,
    Number(t.quantity) * Number(t.pricePerUnitInr),
    `"${String(t.notes || '').replace(/"/g, '""')}"`
  ]);
  const csv = [headers.join(','), ...rows.map(r => r.join(','))].join('\n');
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = 'crypto-transactions-inr.csv';
  a.click();
  URL.revokeObjectURL(url);
  showToast('Exported CSV ledger', 'success');
}

async function init() {
  await initAppShell({
    activePage: 'transactions',
    title: 'Transactions Ledger',
    subtitle: 'Record Buy/Sell trades with weighted-average cost & oversell protection',
    actionsHtml: `<button class="btn btn-primary btn-sm" id="openNewTxBtn">+ Add Transaction</button>`
  });

  await loadData();

  document.getElementById('openNewTxBtn')?.addEventListener('click', () => openCreateModal());
  document.getElementById('closeTxModalBtn')?.addEventListener('click', () => closeModal('txModal'));
  document.getElementById('cancelTxModalBtn')?.addEventListener('click', () => closeModal('txModal'));

  document.querySelectorAll('#txForm [data-txtype]').forEach(btn => {
    btn.addEventListener('click', () => setTxType(btn.dataset.txtype));
  });

  ['txQuantity', 'txPrice', 'txFee'].forEach(id => {
    document.getElementById(id)?.addEventListener('input', updatePreviewTotal);
  });

  document.getElementById('useLivePriceBtn')?.addEventListener('click', () => {
    fillLivePrice(document.getElementById('txCoinSelect').value, true);
  });

  document.getElementById('txForm')?.addEventListener('submit', async e => {
    e.preventDefault();
    const errEl = document.getElementById('txFormError');
    errEl.textContent = '';

    const qty = Number(document.getElementById('txQuantity').value);
    const price = Number(document.getElementById('txPrice').value);
    const fee = Number(document.getElementById('txFee').value || 0);
    const executedRaw = document.getElementById('txExecutedAt').value;

    if (!Number.isFinite(qty) || qty <= 0) {
      errEl.textContent = 'Quantity must be greater than zero.';
      return;
    }
    if (!Number.isFinite(price) || price < 0 || !Number.isFinite(fee) || fee < 0) {
      errEl.textContent = 'Price and fee cannot be negative.';
      return;
    }
    if (!executedRaw || Number.isNaN(new Date(executedRaw).getTime())) {
      errEl.textContent = 'Please provide a valid execution date and time.';
      return;
    }

    const editId = document.getElementById('txEditId').value;
    const payload = {
      coinId: document.getElementById('txCoinSelect').value,
      txType: selectedTxType,
      quantity: qty,
      pricePerUnitInr: price,
      feeInr: fee,
      executedAt: new Date(executedRaw).toISOString(),
      notes: document.getElementById('txNotes').value.trim()
    };

    const saveBtn = document.getElementById('saveTxBtn');
    saveBtn.disabled = true;
    const prevLabel = saveBtn.textContent;
    saveBtn.textContent = 'Saving...';

    try {
      if (editId) {
        await apiClient.updateTransaction(editId, payload);
        showToast('Transaction updated', 'success');
      } else {
        await apiClient.createTransaction(payload);
        showToast('Transaction saved & portfolio updated', 'success');
      }
      closeModal('txModal');
      await loadData();
    } catch (err) {
      errEl.textContent = err.message || 'Unable to save transaction';
    } finally {
      saveBtn.disabled = false;
      saveBtn.textContent = prevLabel;
    }
  });

  ['txSearchInput', 'txCoinFilter', 'txTypeFilter'].forEach(id => {
    document.getElementById(id)?.addEventListener('input', loadData);
    document.getElementById(id)?.addEventListener('change', loadData);
  });

  document.getElementById('exportCsvBtn')?.addEventListener('click', exportCsv);

  // Handle URL shortcut e.g. ?action=add&coin=bitcoin
  const params = new URLSearchParams(window.location.search);
  if (params.get('action') === 'add') {
    openCreateModal(params.get('coin') || '');
  }
}

init();
