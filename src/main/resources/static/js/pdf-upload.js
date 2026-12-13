const maxPdfBytes = 5 * 1024 * 1024;

export async function validatePdfUploads(files) {
    for (const file of files) {
        if (file.size > maxPdfBytes) {
            throw new Error(`${file.name} exceeds the 5 MB limit.`);
        }
        let signature;
        try {
            signature = await file.slice(0, 5).text();
        } catch {
            throw new Error(`Could not read ${file.name}. Choose the file again.`);
        }
        if (signature !== "%PDF-") {
            throw new Error(`${file.name} must be a valid PDF file.`);
        }
    }
}
