// Gestionale: piccoli aiuti nei moduli. Senza JavaScript tutto funziona lo stesso
// (le righe vuote ci sono già), questo rende solo il lavoro più svelto.
(function () {
  'use strict';

  // Rinumera i campi di una riga clonata: rows[3].qty -> rows[4].qty
  function reindex(row, index) {
    row.querySelectorAll('[name],[id],[for]').forEach(function (el) {
      ['name', 'id', 'for'].forEach(function (attr) {
        var v = el.getAttribute(attr);
        // name usa rows[3], id usa rows3 (così li scrive Thymeleaf)
        if (v) el.setAttribute(attr, v.replace(/\[\d+\]/, '[' + index + ']').replace(/^([a-zA-Z]+)\d+/, '$1' + index));
      });
      if (el.matches('input:not([type=hidden]):not([type=checkbox]), textarea')) el.value = '';
      // collegamenti nascosti (riga d'ordine, riga del ricevimento): la riga nuova non li eredita
      if (el.matches('input[data-clear]')) el.value = '';
      if (el.matches('select')) el.selectedIndex = 0;
    });
    row.querySelectorAll('.row-info').forEach(function (el) { el.textContent = ''; });
  }

  function addRow(tbody) {
    var rows = tbody.querySelectorAll('tr');
    var last = rows[rows.length - 1];
    var clone = last.cloneNode(true);
    var next = 0;
    tbody.querySelectorAll('[name]').forEach(function (el) {
      var m = el.getAttribute('name').match(/\[(\d+)\]/);
      if (m) next = Math.max(next, parseInt(m[1], 10) + 1);
    });
    reindex(clone, next);
    tbody.appendChild(clone);
    return clone;
  }

  document.addEventListener('click', function (e) {
    var add = e.target.closest('[data-add-row]');
    if (add) {
      e.preventDefault();
      var row = addRow(document.getElementById(add.getAttribute('data-add-row')));
      var first = row.querySelector('input:not([type=hidden])');
      if (first) first.focus();
      return;
    }
    if (e.target.closest('[data-print]')) {
      e.preventDefault();
      window.print();
      return;
    }
    // "tutte / nessuna" nelle tabelle con le caselle da spuntare
    var all = e.target.closest('[data-check-all]');
    if (all) {
      var boxes = document.querySelectorAll('input[type=checkbox][data-check="' + all.getAttribute('data-check-all') + '"]');
      var on = Array.prototype.some.call(boxes, function (b) { return !b.checked; });
      boxes.forEach(function (b) { b.checked = on; });
      return;
    }
    var x = e.target.closest('.row-x');
    if (x) {
      e.preventDefault();
      var tr = x.closest('tr');
      if (tr.parentNode.querySelectorAll('tr').length > 1) tr.remove();
      else reindex(tr, 0);
    }
  });

  // Lo scanner "scrive" il codice e preme Invio: niente invio del modulo,
  // si passa alla quantità (e se era l'ultima riga se ne aggiunge un'altra).
  document.addEventListener('keydown', function (e) {
    if (e.key !== 'Enter' || !e.target.matches('input.scan')) return;
    e.preventDefault();
    var tr = e.target.closest('tr');
    var qty = tr.querySelector('input.qty');
    if (qty) {
      if (!qty.value) qty.value = '1';
      qty.focus();
      qty.select();
    }
    var tbody = tr.parentNode;
    if (tr === tbody.lastElementChild) addRow(tbody);
  });

  // Invio sulla quantità: si va alla riga dopo, pronti per il prossimo articolo
  document.addEventListener('keydown', function (e) {
    if (e.key !== 'Enter' || !e.target.matches('input.qty')) return;
    e.preventDefault();
    var tr = e.target.closest('tr');
    var next = tr.nextElementSibling || addRow(tr.parentNode);
    var scan = next.querySelector('input.scan');
    if (scan) scan.focus();
  });

  // Conferma prima delle azioni che non si possono disfare
  document.addEventListener('submit', function (e) {
    var msg = e.target.getAttribute('data-confirm');
    var btn = e.submitter;
    if (btn && btn.getAttribute('data-confirm')) msg = btn.getAttribute('data-confirm');
    if (msg && !window.confirm(msg)) e.preventDefault();
  });

  // "Data diversa da adesso": mostra o nasconde data e ora
  function syncToggles() {
    document.querySelectorAll('[data-toggle]').forEach(function (box) {
      var target = document.getElementById(box.getAttribute('data-toggle'));
      if (target) target.classList.toggle('hidden', !box.checked);
    });
  }
  document.addEventListener('change', function (e) {
    if (e.target.matches('[data-toggle]')) syncToggles();
    if (e.target.matches('select[data-autosubmit]')) e.target.form.submit();
  });
  document.addEventListener('DOMContentLoaded', syncToggles);
})();
