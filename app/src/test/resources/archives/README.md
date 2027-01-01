Sample RAR files for `ArchiveTest`, from the [junrar](https://github.com/junrar/junrar) project's test data.
FilesCtrl can't create RAR files itself, so real ones are needed to test reading them:
`rar4.rar` (two 7-byte text files), `rar4-solid.rar` and `rar5-solid.rar` (file1.txt to file9.txt), `rar4-password.rar`,
`rar5-password.rar` and `rar5-hidden-names.rar` (password "junrar"), `rar5-links.rar` (links), `parts.part1.rar` to
`parts.part3.rar` (one archive in three parts) and `rar5-1gb-claim.rar` (asks for a gigabyte of memory).

Small Brotli files, made up for this test (Java has no writer for them): `small.tar.br` holds docs/notes.txt and a.txt,
`notes.txt.br` one line of text, `zeros.bin.br` a gigabyte of zeros.
