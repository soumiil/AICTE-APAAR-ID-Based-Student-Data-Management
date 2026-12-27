/**
 * Triggers a browser file download for a Blob or raw payload.
 * Revocation of the temporary object URL is deferred by 1 second so the browser
 * has enough time to initiate the download before the URL is invalidated.
 *
 * @param {Blob|BlobPart} blobData - Response payload or Blob to download.
 * @param {string} fileName - Suggested filename saved by the browser.
 * @param {string} [mimeType] - Optional MIME type used when wrapping non-Blob data.
 */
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
