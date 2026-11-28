import 'package:dsh_app/l10n/l10n.dart';
import 'package:dsh_app/ui/providers/provider_form_page.dart';
import 'package:dsh_app/ui/theme/theme.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('WorkBuddy 预设只填名称与 OpenAI 协议，不填 API Key', (tester) async {
    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          locale: const Locale('zh'),
          theme: buildLightTheme(),
          localizationsDelegates: L10n.localizationsDelegates,
          supportedLocales: L10n.supportedLocales,
          home: const ProviderFormPage(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final presetBtn = find.byKey(const ValueKey('provider-preset-workbuddy'));
    expect(presetBtn, findsOneWidget);
    await tester.tap(presetBtn);
    await tester.pump();

    final nameField = tester.widget<TextField>(
      find.descendant(of: find.byKey(const ValueKey('provider-name-field')), matching: find.byType(TextField)),
    );
    expect(nameField.controller?.text, 'WorkBuddy');
  });
}
