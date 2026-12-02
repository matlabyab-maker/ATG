ATG - Android to GitHub File Explorer
Version: 1.0

Initial features:
- Select a folder from Android shared storage using the system folder picker.
- Browse files recursively and select multiple files.
- Save a GitHub Personal Access Token encrypted with Android Keystore.
- Upload selected files into a repository while preserving relative folder paths.
- Create one Git commit for the selected files.
- GitHub Actions workflow builds on every branch push and supports manual runs.

GitHub token:
Create a fine-grained Personal Access Token and grant the target repository
Contents: Read and write. Do not share the token or commit it to source control.

Repository field format:
owner/repository

Important:
This is an initial version. Large files are read into memory before upload.
The app currently uploads selected files; it does not yet download repositories,
manage branches, rename/delete remote files, or provide a full two-pane desktop UI.
