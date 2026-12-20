# Keep line numbers & source attributes for crash diagnostics without exposing secrets
-keepattributes SourceFile,LineNumberTable

# Preserve enum names serialized into atomic save.json and diagnostics.json
-keep enum com.example.core.model.BlockColorId { *; }
-keep enum com.example.core.difficulty.DifficultyStage { *; }
-keep enum com.example.persistence.DiagnosticEventType { *; }
