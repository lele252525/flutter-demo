// Piccoli aiuti per i moduli del portale (il portale funziona anche senza JavaScript).
document.addEventListener('DOMContentLoaded', () => {
  // Chiede conferma prima delle operazioni delicate (sospendere, disattivare, rimuovere)
  document.querySelectorAll('form[data-confirm]').forEach((form) => {
    form.addEventListener('submit', (event) => {
      if (!window.confirm(form.dataset.confirm)) {
        event.preventDefault();
      }
    });
  });

  // Selettore di colore collegato al campo #RRGGBB
  document.querySelectorAll('input[type=color][data-color-for]').forEach((picker) => {
    const field = document.getElementById(picker.dataset.colorFor);
    if (!field) return;
    picker.addEventListener('input', () => { field.value = picker.value.toUpperCase(); });
    field.addEventListener('input', () => {
      if (/^#[0-9A-Fa-f]{6}$/.test(field.value)) picker.value = field.value;
    });
  });

  // "Crea il database in automatico" / "Collega un database esistente"
  const existing = document.getElementById('existing-db');
  document.querySelectorAll('input[data-toggle-existing]').forEach((radio) => {
    radio.addEventListener('change', () => {
      existing.classList.toggle('hidden', radio.dataset.toggleExisting === 'hide');
    });
  });
});
