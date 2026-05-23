const jsonInput = document.querySelector("#jsonInput");
const toonOutput = document.querySelector("#toonOutput");
const decodedJson = document.querySelector("#decodedJson");
const errorBox = document.querySelector("#error");

const mode = document.querySelector("#mode");
const rowEncoding = document.querySelector("#rowEncoding");
const typedRowEncoding = document.querySelector("#typedRowEncoding");
const dictionaryEncoding = document.querySelector("#dictionaryEncoding");
const minimumSavings = document.querySelector("#minimumSavings");

const jsonChars = document.querySelector("#jsonChars");
const toonChars = document.querySelector("#toonChars");
const tokens = document.querySelector("#tokens");
const savings = document.querySelector("#savings");
const timing = document.querySelector("#timing");
const reversible = document.querySelector("#reversible");

document.querySelector("#loadSample").addEventListener("click", loadSample);
document.querySelector("#encode").addEventListener("click", encode);
document.querySelector("#decode").addEventListener("click", decode);

loadSample();

async function loadSample() {
  clearError();
  const response = await fetch("/api/toon/sample");
  const payload = await response.json();
  jsonInput.value = payload.json;
  await encode();
}

async function encode() {
  clearError();
  const response = await fetch("/api/toon/encode", {
    method: "POST",
    headers: {"Content-Type": "application/json"},
    body: JSON.stringify({
      json: jsonInput.value,
      strategy: strategy()
    })
  });
  const payload = await response.json();
  if (!response.ok || payload.error) {
    showError(payload.error || "Unable to encode JSON");
    return;
  }

  toonOutput.value = payload.toon;
  decodedJson.value = prettyJson(payload.decodedJson);
  renderMetrics(payload);
}

async function decode() {
  clearError();
  const response = await fetch("/api/toon/decode", {
    method: "POST",
    headers: {"Content-Type": "application/json"},
    body: JSON.stringify({toon: toonOutput.value})
  });
  const payload = await response.json();
  if (!response.ok || payload.error) {
    showError(payload.error || "Unable to decode TOON");
    return;
  }
  decodedJson.value = payload.json;
  timing.textContent = `${payload.decodeMillis.toFixed(3)} ms`;
  reversible.textContent = "decoded";
}

function strategy() {
  return {
    mode: mode.value,
    rowEncodingEnabled: rowEncoding.checked,
    typedRowEncodingEnabled: typedRowEncoding.checked,
    dictionaryEncodingEnabled: dictionaryEncoding.checked,
    minimumSavings: Number(minimumSavings.value || 0)
  };
}

function renderMetrics(payload) {
  const metric = payload.metrics;
  jsonChars.textContent = metric.jsonChars.toLocaleString();
  toonChars.textContent = metric.toonChars.toLocaleString();
  tokens.textContent = `${metric.estimatedJsonTokens.toLocaleString()} -> ${metric.estimatedToonTokens.toLocaleString()}`;
  savings.textContent = `${metric.savingsPercent.toFixed(1)}%`;
  timing.textContent = `${metric.encodeMillis.toFixed(3)} ms`;
  reversible.textContent = payload.reversible ? "yes" : "no";
}

function prettyJson(value) {
  try {
    return JSON.stringify(JSON.parse(value), null, 2);
  } catch {
    return value;
  }
}

function showError(message) {
  errorBox.textContent = message;
  errorBox.hidden = false;
}

function clearError() {
  errorBox.textContent = "";
  errorBox.hidden = true;
}
