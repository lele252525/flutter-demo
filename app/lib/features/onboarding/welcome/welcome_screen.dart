import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/features/onboarding/welcome/welcome_view_model.dart';

/// View: mostra il modulo e passa le azioni al [WelcomeViewModel].
/// È "Stateful" solo perché deve tenere il controller del campo di testo.
class WelcomeScreen extends ConsumerStatefulWidget {
  const WelcomeScreen({super.key});

  @override
  ConsumerState<WelcomeScreen> createState() => _WelcomeScreenState();
}

class _WelcomeScreenState extends ConsumerState<WelcomeScreen> {
  final _codeController = TextEditingController();

  @override
  void dispose() {
    _codeController.dispose();
    super.dispose();
  }

  void _submit() => ref.read(welcomeViewModelProvider.notifier).joinStore(_codeController.text);

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final state = ref.watch(welcomeViewModelProvider);
    final isLoading = state.isLoading;
    final errorText = switch (state) {
      AsyncError(error: TenantNotFoundException()) => l10n.tenantNotFound,
      AsyncError(error: NetworkException()) => l10n.networkError,
      AsyncError() => l10n.genericError,
      _ => null,
    };

    return Scaffold(
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  const Icon(Icons.storefront, size: 72),
                  const SizedBox(height: 16),
                  Text(
                    l10n.welcomeTitle,
                    textAlign: TextAlign.center,
                    style: Theme.of(context).textTheme.headlineMedium,
                  ),
                  const SizedBox(height: 8),
                  Text(l10n.welcomeSubtitle, textAlign: TextAlign.center),
                  const SizedBox(height: 32),
                  TextField(
                    controller: _codeController,
                    enabled: !isLoading,
                    textCapitalization: TextCapitalization.characters,
                    textInputAction: TextInputAction.go,
                    onSubmitted: (_) => _submit(),
                    decoration: InputDecoration(
                      labelText: l10n.storeCodeLabel,
                      helperText: l10n.demoCodesHint,
                      errorText: errorText,
                      border: const OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 16),
                  FilledButton(
                    onPressed: isLoading ? null : _submit,
                    child: isLoading
                        ? const SizedBox.square(
                            dimension: 20,
                            child: CircularProgressIndicator(strokeWidth: 2),
                          )
                        : Text(l10n.enterButton),
                  ),
                  const SizedBox(height: 8),
                  OutlinedButton.icon(
                    onPressed: isLoading ? null : () => context.push(Routes.scanQr),
                    icon: const Icon(Icons.qr_code_scanner),
                    label: Text(l10n.scanQrButton),
                  ),
                  const SizedBox(height: 32),
                  TextButton(
                    onPressed: isLoading ? null : () => context.push(Routes.login),
                    child: Text(l10n.merchantLoginButton),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
