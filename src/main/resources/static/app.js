const $ = (id) => document.getElementById(id);
const esc = (s) => String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
const inr = (n) => (n == null ? "–" : "₹" + Number(n).toLocaleString("en-IN", { minimumFractionDigits: 2 }));
const CHIP = { OK: "ok", WARN: "warn", ERROR: "bad" };
let items = [];

async function upload(file) {
  const fd = new FormData();
  fd.append("file", file);
  $("err").textContent = "Reading…";
  const r = await fetch("/api/invoices", { method: "POST", body: fd });
  const body = await r.json();
  if (!r.ok) { $("err").textContent = body.error || r.status; return; }
  $("err").textContent = "";
  await load();
  show(body.id);
}

function show(id) {
  const p = items.find((x) => x.id === id);
  if (!p) return;
  const d = p.data;
  $("detail").style.display = "";
  $("dTitle").textContent = `${d.invoiceNumber || "Unknown invoice"} · ${p.fileName}`;
  $("dStatus").textContent = p.status;
  $("dStatus").className = "chip " + CHIP[p.status];
  const rows = [["Seller", d.sellerName], ["Seller GSTIN", d.sellerGstin], ["Buyer GSTIN", d.buyerGstin], ["Date", d.invoiceDate],
    ["Place of supply", d.placeOfSupply], ["HSN/SAC", (d.hsnCodes || []).join(", ")], ["Taxable value", inr(d.taxableValue)],
    ["CGST", inr(d.cgst)], ["SGST", inr(d.sgst)], ["IGST", inr(d.igst)], ["Total", inr(d.total)], ["Read using", p.method]];
  $("dFields").innerHTML = rows.map(([k, v]) => `<b>${k}</b><span>${esc(v || "–")}</span>`).join("");
  $("dFindings").innerHTML = p.findings.map((f) => `<tr><td><span class="chip ${CHIP[f.level]}">${f.level}</span></td><td><code>${esc(f.code)}</code></td><td>${esc(f.message)}</td></tr>`).join("");
}
window.show = show;
window.del = async (id) => { await fetch(`/api/invoices/${id}`, { method: "DELETE" }); load(); };

async function load() {
  items = await (await fetch("/api/invoices")).json();
  $("cnt").textContent = items.length;
  ["OK", "WARN", "ERROR"].forEach((s, i) => ($(["ok", "warn", "bad"][i]).textContent = items.filter((x) => x.status === s).length));
  $("list").innerHTML = items.map((p) => `<tr><td><a href="#" onclick="show(${p.id});return false">${esc(p.fileName)}</a></td><td>${esc(p.data.invoiceNumber || "–")}</td>
    <td>${esc(p.data.sellerGstin || "–")}</td><td class="r">${inr(p.data.total)}</td><td><span class="chip ${CHIP[p.status]}">${p.status}</span></td>
    <td><button class="pill" onclick="del(${p.id})">Delete</button></td></tr>`).join("") || '<tr><td colspan="6" class="empty">Nothing uploaded yet.</td></tr>';
}

const drop = $("drop");
drop.onclick = () => $("file").click();
$("file").onchange = (e) => e.target.files[0] && upload(e.target.files[0]);
drop.ondragover = (e) => { e.preventDefault(); drop.classList.add("hover"); };
drop.ondragleave = () => drop.classList.remove("hover");
drop.ondrop = (e) => { e.preventDefault(); drop.classList.remove("hover"); e.dataTransfer.files[0] && upload(e.dataTransfer.files[0]); };
load();
