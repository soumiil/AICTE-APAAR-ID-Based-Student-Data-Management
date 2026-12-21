export function downloadBlob(blobData, fileName, mimeType) {
  const blob = blobData instanceof Blob
    ? blobData
    : new Blob([blobData], mimeType ? { type: mimeType } : undefined);
  const url = window.URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.setAttribute('download', fileName);
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.setTimeout(() => window.URL.revokeObjectURL(url), 1000);
}
