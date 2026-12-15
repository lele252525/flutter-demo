import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/l10n/localized_text.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/features/customer/catalog/catalog_view_model.dart';

/// Vetrina del negozio vista dal cliente.
class CustomerCatalogScreen extends ConsumerWidget {
  const CustomerCatalogScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final products = ref.watch(customerCatalogViewModelProvider);
    final viewModel = ref.read(customerCatalogViewModelProvider.notifier);

    return products.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (error, _) => ErrorView(onRetry: viewModel.refresh, error: error),
      data: (items) {
        if (items.isEmpty) return Center(child: Text(l10n.noProducts));
        return RefreshIndicator(
          onRefresh: viewModel.refresh,
          child: ListView.separated(
            itemCount: items.length,
            separatorBuilder: (_, _) => const Divider(height: 1),
            itemBuilder: (context, index) {
              final product = items[index];
              return ListTile(
                leading: const Icon(Icons.shopping_bag_outlined),
                title: Text(product.name.inLocale(locale)),
                trailing: Text(
                  formatPrice(product.price, locale),
                  style: Theme.of(context).textTheme.titleMedium,
                ),
              );
            },
          ),
        );
      },
    );
  }
}
