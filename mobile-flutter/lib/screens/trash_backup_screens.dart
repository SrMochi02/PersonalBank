import 'dart:io';
import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';
import '../core/app_theme.dart';
import '../core/i18n.dart';
import '../core/models.dart';
import '../services/boveda_services.dart';

/// Pantalla dedicada de Papelera: permite restaurar (Undo) cualquier registro eliminado o vaciarla.
class TrashScreen extends StatefulWidget {
  final BovedaRepository repo;
  final Future<void> Function() onChanged;
  final void Function(String msg, {bool error}) onToast;

  const TrashScreen({
    super.key,
    required this.repo,
    required this.onChanged,
    required this.onToast,
  });

  @override
  State<TrashScreen> createState() => _TrashScreenState();
}

class _TrashScreenState extends State<TrashScreen> {
  List<Map<String, dynamic>> _items = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final rows = await widget.repo.listTrash();
    if (!mounted) return;
    setState(() {
      _items = rows;
      _loading = false;
    });
  }

  @override
  Widget build(BuildContext context) {
    final pal = IosPalette.of(context);
    return Scaffold(
      backgroundColor: pal.bg,
      appBar: AppBar(
        title: Text(S.t('trash.title')),
        actions: [
          if (_items.isNotEmpty)
            TextButton(
              onPressed: () async {
                final ok = await showDialog<bool>(
                  context: context,
                  builder: (dCtx) => AlertDialog(
                    title: Text(S.t('trash.clear_q')),
                    content: Text(S.t('trash.clear_body')),
                    actions: [
                      TextButton(onPressed: () => Navigator.pop(dCtx, false), child: Text(S.t('sheet.cancel'))),
                      FilledButton(
                        style: FilledButton.styleFrom(backgroundColor: pal.red),
                        onPressed: () => Navigator.pop(dCtx, true),
                        child: Text(S.t('trash.clear_all')),
                      ),
                    ],
                  ),
                );
                if (ok != true) return;
                await widget.repo.emptyTrash();
                await _load();
                await widget.onChanged();
                widget.onToast(S.t('trash.cleared_toast'));
              },
              child: Text(S.t('trash.clear_all'), style: TextStyle(color: pal.red, fontWeight: FontWeight.w600)),
            ),
        ],
      ),
      body: _loading
          ? const Center(child: CupertinoActivityIndicator())
          : _items.isEmpty
              ? Center(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(CupertinoIcons.trash, size: 44, color: pal.subtle),
                      const SizedBox(height: 10),
                      Text(S.t('trash.empty'), style: TextStyle(color: pal.muted, fontSize: 14)),
                    ],
                  ),
                )
              : ListView(
                  padding: const EdgeInsets.fromLTRB(16, 10, 16, 28),
                  children: [
                    Material(
                      color: pal.card,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(18),
                        side: BorderSide(color: pal.border, width: 0.7),
                      ),
                      clipBehavior: Clip.antiAlias,
                      child: Column(
                        children: List.generate(_items.length, (i) {
                          final it = _items[i];
                          final delAt = (it['deleted_at'] as String? ?? '');
                          final shortDate = (delAt.length >= 16 ? delAt.substring(0, 16) : delAt).replaceAll('T', ' ');
                          return Column(
                            children: [
                              ListTile(
                                title: Text(
                                  it['title'] as String? ?? '',
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5, color: pal.ink),
                                ),
                                subtitle: Text(
                                  '${it['subtitle']} · ${Money.formatUsd(((it['amount_cents'] as num?) ?? 0).toInt())}\n$shortDate',
                                  style: TextStyle(fontSize: 12, color: pal.muted),
                                ),
                                isThreeLine: true,
                                trailing: OutlinedButton(
                                  style: OutlinedButton.styleFrom(
                                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                                    foregroundColor: pal.blue,
                                  ),
                                  onPressed: () async {
                                    await widget.repo.restoreFromTrash(it['table'] as String, it['id'] as String);
                                    await _load();
                                    await widget.onChanged();
                                    widget.onToast(S.t('trash.restored_toast'));
                                  },
                                  child: Text(S.t('trash.restore'), style: const TextStyle(fontSize: 12.5)),
                                ),
                              ),
                              if (i < _items.length - 1) const Divider(indent: 16, height: 1),
                            ],
                          );
                        }),
                      ),
                    ),
                  ],
                ),
    );
  }
}

/// Sub-pantalla de Ajustes: Copias de Seguridad locales (Exportar / Compartir / Restaurar) + acceso a Papelera.
class BackupAndTrashScreen extends StatefulWidget {
  final BovedaRepository repo;
  final Future<void> Function() onReload;
  final VoidCallback onIgnoreNextResume;
  final void Function(String msg, {bool error}) onToast;

  const BackupAndTrashScreen({
    super.key,
    required this.repo,
    required this.onReload,
    required this.onIgnoreNextResume,
    required this.onToast,
  });

  @override
  State<BackupAndTrashScreen> createState() => _BackupAndTrashScreenState();
}

class _BackupAndTrashScreenState extends State<BackupAndTrashScreen> {
  List<FileSystemEntity> _backups = [];
  int _trashCount = 0;

  @override
  void initState() {
    super.initState();
    _loadFiles();
  }

  Future<Directory> _backupDir() async {
    final docs = await getApplicationDocumentsDirectory();
    final dir = Directory(p.join(docs.path, 'backups', widget.repo.activeProfileSlotId));
    if (!dir.existsSync()) dir.createSync(recursive: true);
    return dir;
  }

  Future<void> _loadFiles() async {
    try {
      final dir = await _backupDir();
      final files = dir.listSync().where((e) => e.path.endsWith('.json')).toList()
        ..sort((a, b) => b.path.compareTo(a.path));
      final trash = await widget.repo.listTrash();
      if (!mounted) return;
      setState(() {
        _backups = files;
        _trashCount = trash.length;
      });
    } catch (_) {
      final trash = await widget.repo.listTrash();
      if (!mounted) return;
      setState(() => _trashCount = trash.length);
    }
  }

  Future<File> _createBackupFile() async {
    final dir = await _backupDir();
    final now = DateTime.now();
    final stamp = '${now.year}-${now.month.toString().padLeft(2, "0")}-${now.day.toString().padLeft(2, "0")}_${now.hour.toString().padLeft(2, "0")}${now.minute.toString().padLeft(2, "0")}';
    final fileName = 'PersonalBank_${widget.repo.activeProfileSlot.label.replaceAll(RegExp(r'[^a-zA-Z0-9_-]'), '')}_$stamp.json';
    final file = File(p.join(dir.path, fileName));
    final json = await widget.repo.exportBackupJson();
    await file.writeAsString(json);
    await _loadFiles();
    return file;
  }

  @override
  Widget build(BuildContext context) {
    final pal = IosPalette.of(context);
    return Scaffold(
      backgroundColor: pal.bg,
      appBar: AppBar(title: Text(S.t('backup.title'))),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 32),
        children: [
          // Papelera rápida
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: BorderSide(color: pal.border, width: 0.7),
            ),
            clipBehavior: Clip.antiAlias,
            child: ListTile(
              onTap: () async {
                await Navigator.push(
                  context,
                  CupertinoPageRoute(
                    builder: (_) => TrashScreen(
                      repo: widget.repo,
                      onChanged: widget.onReload,
                      onToast: widget.onToast,
                    ),
                  ),
                );
                _loadFiles();
              },
              leading: Container(
                width: 36,
                height: 36,
                decoration: BoxDecoration(color: pal.amberSoft, borderRadius: BorderRadius.circular(10)),
                child: Icon(CupertinoIcons.trash_fill, color: pal.amber, size: 19),
              ),
              title: Text(S.t('trash.title'), style: TextStyle(fontWeight: FontWeight.w700, color: pal.ink)),
              subtitle: Text(S.t('trash.sub'), style: TextStyle(fontSize: 12, color: pal.muted)),
              trailing: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (_trashCount > 0)
                    Container(
                      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                      decoration: BoxDecoration(color: pal.amberSoft, borderRadius: BorderRadius.circular(10)),
                      child: Text('$_trashCount', style: TextStyle(color: pal.amber, fontWeight: FontWeight.w700, fontSize: 12)),
                    ),
                  const SizedBox(width: 6),
                  Icon(CupertinoIcons.chevron_right, size: 16, color: pal.subtle),
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),

          // Crear y compartir backup
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: BorderSide(color: pal.border, width: 0.7),
            ),
            clipBehavior: Clip.antiAlias,
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(S.t('backup.sub'), style: TextStyle(fontSize: 13, color: pal.muted)),
                  const SizedBox(height: 14),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton.icon(
                      onPressed: () async {
                        try {
                          final file = await _createBackupFile();
                          widget.onToast(S.tf('backup.created_toast', [p.basename(file.path)]));
                        } catch (e) {
                          widget.onToast(e.toString(), error: true);
                        }
                      },
                      icon: const Icon(CupertinoIcons.tray_arrow_down_fill, size: 18),
                      label: Text(S.t('backup.create_btn')),
                    ),
                  ),
                  const SizedBox(height: 10),
                  SizedBox(
                    width: double.infinity,
                    child: OutlinedButton.icon(
                      onPressed: () async {
                        try {
                          widget.onIgnoreNextResume();
                          final file = await _createBackupFile();
                          await Share.shareXFiles([XFile(file.path)], text: 'PersonalBank Backup');
                        } catch (e) {
                          widget.onToast(e.toString(), error: true);
                        }
                      },
                      icon: const Icon(CupertinoIcons.share, size: 17),
                      label: Text(S.t('backup.share_btn')),
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 20),

          Padding(
            padding: const EdgeInsets.only(left: 6, bottom: 8),
            child: Text(
              S.t('backup.list_header'),
              style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700, letterSpacing: 0.55, color: pal.subtle),
            ),
          ),
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: BorderSide(color: pal.border, width: 0.7),
            ),
            clipBehavior: Clip.antiAlias,
            child: _backups.isEmpty
                ? Padding(
                    padding: const EdgeInsets.all(20),
                    child: Text(S.t('backup.list_empty'), style: TextStyle(color: pal.muted, fontSize: 13)),
                  )
                : Column(
                    children: List.generate(_backups.length, (i) {
                      final f = File(_backups[i].path);
                      final name = p.basename(f.path);
                      return Column(
                        children: [
                          ListTile(
                            leading: Icon(CupertinoIcons.doc_text_fill, color: pal.blue, size: 22),
                            title: Text(name, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(fontWeight: FontWeight.w600, fontSize: 13.5, color: pal.ink)),
                            trailing: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                IconButton(
                                  icon: Icon(CupertinoIcons.arrow_counterclockwise_circle_fill, color: pal.green, size: 22),
                                  onPressed: () async {
                                    final ok = await showDialog<bool>(
                                      context: context,
                                      builder: (dCtx) => AlertDialog(
                                        title: Text(S.t('backup.restore_q')),
                                        content: Text(S.tf('backup.restore_body', [name])),
                                        actions: [
                                          TextButton(onPressed: () => Navigator.pop(dCtx, false), child: Text(S.t('sheet.cancel'))),
                                          FilledButton(onPressed: () => Navigator.pop(dCtx, true), child: Text(S.t('trash.restore'))),
                                        ],
                                      ),
                                    );
                                    if (ok != true) return;
                                    final raw = await f.readAsString();
                                    final count = await widget.repo.importBackupJson(raw);
                                    await widget.onReload();
                                    widget.onToast(S.tf('backup.restored_toast', [count]));
                                  },
                                ),
                                IconButton(
                                  icon: Icon(CupertinoIcons.share, color: pal.blue, size: 19),
                                  onPressed: () async {
                                    widget.onIgnoreNextResume();
                                    await Share.shareXFiles([XFile(f.path)], text: 'PersonalBank Backup');
                                  },
                                ),
                              ],
                            ),
                          ),
                          if (i < _backups.length - 1) const Divider(indent: 52, height: 1),
                        ],
                      );
                    }),
                  ),
          ),
        ],
      ),
    );
  }
}
