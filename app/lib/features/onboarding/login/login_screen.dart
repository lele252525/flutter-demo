import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/features/onboarding/login/login_view_model.dart';

class LoginScreen extends ConsumerStatefulWidget {
  const LoginScreen({super.key});

  @override
  ConsumerState<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends ConsumerState<LoginScreen> {
  final _emailController = TextEditingController();
  final _passwordController = TextEditingController();

  @override
  void initState() {
    super.initState();
    // Accesso scaduto: l'email è già quella giusta, manca solo la password.
    final reauth = ref.read(reauthProvider);
    if (reauth != null) _emailController.text = reauth.email;
  }

  @override
  void dispose() {
    _emailController.dispose();
    _passwordController.dispose();
    super.dispose();
  }

  // Con l'accesso scaduto si rientra nello stesso negozio di prima.
  void _submit({String? storeCode}) => ref.read(loginViewModelProvider.notifier).signIn(
        email: _emailController.text,
        password: _passwordController.text,
        storeCode: storeCode ?? ref.read(reauthProvider)?.storeCode,
      );

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final state = ref.watch(loginViewModelProvider);
    final reauth = ref.watch(reauthProvider);
    final isLoading = state.isLoading;
    final errorText = switch (state) {
      AsyncError(error: InvalidCredentialsException()) => l10n.invalidCredentials,
      AsyncError(error: NetworkException()) => l10n.networkError,
      AsyncError(error: TenantSelectionRequiredException()) => null,
      AsyncError() => l10n.genericError,
      _ => null,
    };
    // Chi lavora in più negozi sceglie qui dove entrare.
    final stores = switch (state) {
      AsyncError(error: TenantSelectionRequiredException(:final stores)) => stores,
      _ => const <({String code, String name})>[],
    };

    return Scaffold(
      appBar: AppBar(
        title: Text(l10n.loginTitle),
        // Con l'accesso scaduto non c'è una schermata a cui tornare con la freccia.
        automaticallyImplyLeading: reauth == null,
      ),
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  if (reauth != null) ...[
                    Card(
                      child: ListTile(
                        leading: const Icon(Icons.lock_clock_outlined),
                        title: Text(l10n.sessionExpiredTitle),
                        subtitle: Text(l10n.sessionExpiredMessage(reauth.storeName)),
                      ),
                    ),
                    const SizedBox(height: 24),
                  ],
                  TextField(
                    controller: _emailController,
                    enabled: !isLoading,
                    keyboardType: TextInputType.emailAddress,
                    autofillHints: const [AutofillHints.email],
                    decoration: InputDecoration(
                      labelText: l10n.emailLabel,
                      border: const OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 16),
                  TextField(
                    controller: _passwordController,
                    enabled: !isLoading,
                    obscureText: true,
                    autofillHints: const [AutofillHints.password],
                    onSubmitted: (_) => _submit(),
                    decoration: InputDecoration(
                      labelText: l10n.passwordLabel,
                      errorText: errorText,
                      border: const OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 8),
                  if (reauth == null)
                    Text(l10n.demoLoginHint, style: Theme.of(context).textTheme.bodySmall),
                  const SizedBox(height: 24),
                  FilledButton(
                    onPressed: isLoading ? null : _submit,
                    child: isLoading
                        ? const SizedBox.square(
                            dimension: 20,
                            child: CircularProgressIndicator(strokeWidth: 2),
                          )
                        : Text(l10n.loginButton),
                  ),
                  if (reauth != null) ...[
                    const SizedBox(height: 8),
                    TextButton(
                      onPressed: isLoading
                          ? null
                          : () => ref.read(loginViewModelProvider.notifier).backToStart(),
                      child: Text(l10n.backToStart),
                    ),
                  ],
                  if (stores.isNotEmpty) ...[
                    const SizedBox(height: 32),
                    Text(l10n.selectTenantTitle, style: Theme.of(context).textTheme.titleMedium),
                    const SizedBox(height: 8),
                    for (final store in stores)
                      Card(
                        child: ListTile(
                          leading: const Icon(Icons.storefront),
                          title: Text(store.name),
                          subtitle: Text(store.code),
                          trailing: const Icon(Icons.chevron_right),
                          onTap: () => _submit(storeCode: store.code),
                        ),
                      ),
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
