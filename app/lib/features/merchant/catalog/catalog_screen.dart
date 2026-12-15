import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/l10n/localized_text.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/features/merchant/catalog/catalog_view_model.dart';

/// Catalogo visto da titolare e staff.
class MerchantCatalogScreen extends ConsumerWidget {
  const MerchantCatalogScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final products = ref.watch(merchantCatalogViewModelProvider);
    final viewModel = ref.read(merchantCatalogViewModelProvider.notifier);

    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(l10n.comingSoon))),
        icon: const Icon(Icons.add),
        label: Text(l10n.addProduct),
      ),
      body: products.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(onRetry: viewModel.refresh, error: error),
        data: (items) {
          if (items.isEmpty) return Center(child: Text(l10n.noProducts));
          return RefreshIndicator(
            onRefresh: viewModel.refresh,
            child: ListView.separated(
              padding: const EdgeInsets.only(bottom: 88), // spazio per il pulsante
              itemCount: items.length,
              separatorBuilder: (_, _) => const Divider(height: 1),
              itemBuilder: (context, index) {
                final product = items[index];
                return ListTile(
                  leading: Icon(
                    product.visible ? Icons.visibility_outlined : Icons.visibility_off_outlined,
                  ),
                  title: Text(product.name.inLocale(locale)),
                  subtitle: product.visible ? null : Text(l10n.hiddenProduct),
                  trailing: Text(formatPrice(product.price, locale)),
                );
              },
            ),
          );
        },
      ),
    );
  }
}
