# Fichier M3 – R8-Regeln. Die Bibliotheken bringen ihre eigenen Regeln mit.
# WorkManager erzeugt den Worker per Reflexion über den Klassennamen.
-keep class io.github.consti75.fichierm3.transfer.TransferWorker { <init>(...); }
-keep class io.github.consti75.fichierm3.backup.BackupWorker { <init>(...); }
