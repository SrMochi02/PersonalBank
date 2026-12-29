import 'dart:math' as math;
import 'package:flutter/material.dart';
import '../core/app_theme.dart';
import '../core/i18n.dart';
import '../core/models.dart';

const List<Color> _chartColors = [
  Color(0xFF0A84FF),
  Color(0xFF30D158),
  Color(0xFFFF9F0A),
  Color(0xFF5E5CE6),
  Color(0xFFFF453A),
  Color(0xFF64D2FF),
  Color(0xFFBF5AF2),
  Color(0xFFFF375F),
];

/// Gráfica de Dona (Donut Chart) vectorial para distribución de gastos por categoría.
class CategoryDonutChart extends StatelessWidget {
  final List<Map<String, dynamic>> categories;

  const CategoryDonutChart({super.key, required this.categories});

  @override
  Widget build(BuildContext context) {
    final p = IosPalette.of(context);
    final nonZero = categories
        .where((c) => ((c['spent_cents'] as num?) ?? 0).toInt() > 0)
        .toList();
    final total = nonZero.fold<int>(0, (s, c) => s + ((c['spent_cents'] as num?) ?? 0).toInt());

    if (nonZero.isEmpty || total <= 0) {
      return Padding(
        padding: const EdgeInsets.symmetric(vertical: 22),
        child: Center(
          child: Text(S.t('chart.no_data'), style: TextStyle(color: p.muted, fontSize: 13)),
        ),
      );
    }

    final topSlices = nonZero.take(6).toList();
    return Column(
      children: [
        SizedBox(
          height: 176,
          child: Row(
            children: [
              SizedBox(
                width: 150,
                height: 150,
                child: Stack(
                  alignment: Alignment.center,
                  children: [
                    CustomPaint(
                      size: const Size(146, 146),
                      painter: _DonutPainter(
                        values: topSlices.map((e) => ((e['spent_cents'] as num?) ?? 0).toDouble()).toList(),
                        total: total.toDouble(),
                        trackColor: p.elevated,
                      ),
                    ),
                    Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          S.t('chart.total'),
                          style: TextStyle(fontSize: 9.5, fontWeight: FontWeight.w700, letterSpacing: 0.6, color: p.subtle),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          Money.formatUsd(total),
                          style: TextStyle(
                            fontSize: 15,
                            fontWeight: FontWeight.w700,
                            color: p.ink,
                            fontFeatures: const [FontFeature.tabularFigures()],
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: List.generate(topSlices.length, (i) {
                    final item = topSlices[i];
                    final cents = ((item['spent_cents'] as num?) ?? 0).toInt();
                    final pct = total > 0 ? ((cents * 100.0) / total).round() : 0;
                    final label = S.categoryLabel(item['category'] as String?);
                    return Padding(
                      padding: const EdgeInsets.symmetric(vertical: 3.5),
                      child: Row(
                        children: [
                          Container(
                            width: 9,
                            height: 9,
                            decoration: BoxDecoration(
                              color: _chartColors[i % _chartColors.length],
                              shape: BoxShape.circle,
                            ),
                          ),
                          const SizedBox(width: 7),
                          Expanded(
                            child: Text(
                              label,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: p.ink),
                            ),
                          ),
                          const SizedBox(width: 6),
                          Text(
                            '$pct%',
                            style: TextStyle(
                              fontSize: 11.5,
                              fontWeight: FontWeight.w700,
                              color: p.muted,
                              fontFeatures: const [FontFeature.tabularFigures()],
                            ),
                          ),
                        ],
                      ),
                    );
                  }),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _DonutPainter extends CustomPainter {
  final List<double> values;
  final double total;
  final Color trackColor;

  _DonutPainter({required this.values, required this.total, required this.trackColor});

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    const strokeW = 20.0;
    final radius = (math.min(size.width, size.height) - strokeW) / 2;
    final rect = Rect.fromCircle(center: center, radius: radius);

    final trackPaint = Paint()
      ..color = trackColor
      ..style = PaintingStyle.stroke
      ..strokeWidth = strokeW;
    canvas.drawCircle(center, radius, trackPaint);

    if (total <= 0) return;
    double start = -math.pi / 2;
    for (int i = 0; i < values.length; i++) {
      final sweep = (values[i] / total) * math.pi * 2;
      if (sweep <= 0) continue;
      final paint = Paint()
        ..color = _chartColors[i % _chartColors.length]
        ..style = PaintingStyle.stroke
        ..strokeWidth = strokeW
        ..strokeCap = StrokeCap.butt;
      canvas.drawArc(rect, start, math.max(0.02, sweep - 0.025), false, paint);
      start += sweep;
    }
  }

  @override
  bool shouldRepaint(covariant _DonutPainter oldDelegate) => true;
}

/// Gráfica de barras redondeadas de gasto diario (últimos 7 días).
class WeeklySpendBarsChart extends StatelessWidget {
  final List<Map<String, dynamic>> days;

  const WeeklySpendBarsChart({super.key, required this.days});

  @override
  Widget build(BuildContext context) {
    final p = IosPalette.of(context);
    if (days.isEmpty) {
      return Padding(
        padding: const EdgeInsets.symmetric(vertical: 18),
        child: Center(child: Text(S.t('chart.no_data'), style: TextStyle(color: p.muted, fontSize: 13))),
      );
    }
    int maxCents = 1;
    for (final d in days) {
      final c = ((d['spent_cents'] as num?) ?? 0).toInt();
      if (c > maxCents) maxCents = c;
    }

    return SizedBox(
      height: 152,
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.end,
        children: List.generate(days.length, (i) {
          final d = days[i];
          final cents = ((d['spent_cents'] as num?) ?? 0).toInt();
          final label = (d['label'] as String?) ?? '';
          final isToday = i == days.length - 1;
          final ratio = cents > 0 ? (cents / maxCents).clamp(0.08, 1.0) : 0.04;
          return Expanded(
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 4),
              child: Column(
                mainAxisAlignment: MainAxisAlignment.end,
                children: [
                  if (cents > 0)
                    FittedBox(
                      fit: BoxFit.scaleDown,
                      child: Text(
                        Money.formatUsd(cents),
                        style: TextStyle(
                          fontSize: 9.5,
                          fontWeight: FontWeight.w600,
                          color: isToday ? p.blue : p.muted,
                          fontFeatures: const [FontFeature.tabularFigures()],
                        ),
                      ),
                    )
                  else
                    const SizedBox(height: 12),
                  const SizedBox(height: 5),
                  Container(
                    height: 92 * ratio,
                    width: 24,
                    decoration: BoxDecoration(
                      color: cents > 0 ? (isToday ? p.blue : p.indigo) : p.elevated,
                      borderRadius: BorderRadius.circular(7),
                    ),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    label,
                    style: TextStyle(
                      fontSize: 10,
                      fontWeight: isToday ? FontWeight.w700 : FontWeight.w500,
                      color: isToday ? p.ink : p.subtle,
                    ),
                  ),
                ],
              ),
            ),
          );
        }),
      ),
    );
  }
}
